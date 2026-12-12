package com.internplatform.moderation;

import com.internplatform.ats.access.CompanyAccessResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.time.OffsetDateTime;
import java.util.*;

@Service
public class ModerationService {
    private final JdbcTemplate jdbc;
    private final CompanyAccessResolver companies;
    public ModerationService(JdbcTemplate jdbc, CompanyAccessResolver companies) {
        this.jdbc = jdbc; this.companies = companies;
    }
    public enum TargetType { INTERNSHIP, COMPANY, APPLICANT }
    public enum Reason { FRAUD, HARASSMENT, INAPPROPRIATE, DISCRIMINATION, SPAM, OTHER }
    public enum Decision { DISMISS, REMOVE_LISTING, SUSPEND_TARGET }
    public record Target(UUID internshipId, UUID companyId, UUID internId) {}
    public record Block(UUID id, String name, String kind, OffsetDateTime createdAt) {}
    public record Report(UUID id, String targetType, UUID targetId, UUID internshipId, String targetName,
                         String listingDescription, String reason, String details, String status, String resolution,
                         OffsetDateTime createdAt, OffsetDateTime reviewedAt) {}

    private ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "Content not found"); }
    private UUID intern(UUID user) {
        return jdbc.query("SELECT id FROM intern_profiles WHERE user_id=?", (rs,n)->rs.getObject(1,UUID.class),user)
                .stream().findFirst().orElseThrow(this::missing);
    }
    private boolean isIntern(UUID user) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM users WHERE id=? AND role='INTERN')", Boolean.class,user));
    }
    private UUID company(UUID user) { return companies.requireActiveMember(user).companyProfileId(); }
    private UUID ownedCompany(UUID user) { return companies.requireOwner(user).companyProfileId(); }
    public Set<UUID> blockedCompanies(UUID internId) {
        return new HashSet<>(jdbc.query("SELECT company_profile_id FROM marketplace_blocks WHERE intern_profile_id=?", (rs,n)->rs.getObject(1,UUID.class),internId));
    }
    public boolean companyVisible(UUID companyId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM company_profiles c JOIN users u ON u.id=c.user_id WHERE c.id=? AND c.approval_status='APPROVED' AND u.enabled)",Boolean.class,companyId));
    }
    public Set<UUID> hiddenListings(UUID internId) {
        return new HashSet<>(jdbc.query("SELECT internship_id FROM moderation_hidden_listings WHERE intern_profile_id=?", (rs,n)->rs.getObject(1,UUID.class),internId));
    }
    public void requireVisible(UUID internId, UUID companyId, UUID listingId) {
        if (blockedCompanies(internId).contains(companyId) || hiddenListings(internId).contains(listingId) || !companyVisible(companyId)) throw missing();
    }
    // An intern can report a visible, eligible listing or a listing they previously applied to.
    private Target listing(UUID user, UUID listingId) {
        UUID internId=intern(user);
        return jdbc.query("""
            SELECT i.id,i.company_profile_id FROM internships i JOIN company_profiles c ON c.id=i.company_profile_id
            JOIN intern_profiles p ON p.id=? JOIN users u ON u.id=c.user_id WHERE i.id=? AND
            ((i.status='OPEN' AND i.application_deadline >= (now() AT TIME ZONE 'UTC')::date AND c.approval_status='APPROVED' AND u.enabled
              AND p.onboarding_completed_at IS NOT NULL AND (i.minimum_academic_year IS NULL OR (p.academic_level='UNIVERSITY' AND p.academic_year>=i.minimum_academic_year))
              AND NOT EXISTS(SELECT 1 FROM marketplace_blocks b WHERE b.intern_profile_id=p.id AND b.company_profile_id=c.id))
             OR EXISTS(SELECT 1 FROM internship_applications a WHERE a.internship_id=i.id AND a.intern_profile_id=p.id))
            """,(rs,n)->new Target(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),internId),internId,listingId).stream().findFirst().orElseThrow(this::missing);
    }
    private Target applicant(UUID user, UUID applicationId, boolean ownerOnly) {
        UUID companyId=ownerOnly?ownedCompany(user):company(user);
        return jdbc.query("SELECT a.internship_id,a.intern_profile_id FROM moderation_visible_applications a JOIN internships i ON i.id=a.internship_id WHERE a.id=? AND i.company_profile_id=?",
                (rs,n)->new Target(rs.getObject(1,UUID.class),companyId,rs.getObject(2,UUID.class)),applicationId,companyId).stream().findFirst().orElseThrow(this::missing);
    }
    @Transactional
    public void report(UUID user, TargetType type, UUID contextId, Reason reason, String details) {
        boolean intern = isIntern(user);
        if (intern == (type==TargetType.APPLICANT)) throw missing();
        Target t=intern?listing(user,contextId):applicant(user,contextId,false);
        UUID targetId=switch(type) { case INTERNSHIP -> t.internshipId(); case COMPANY -> t.companyId(); case APPLICANT -> t.internId(); };
        String name = switch(type) {
            case INTERNSHIP -> jdbc.queryForObject("SELECT title FROM internships WHERE id=?",String.class,t.internshipId());
            case COMPANY -> jdbc.queryForObject("SELECT company_name FROM company_profiles WHERE id=?",String.class,t.companyId());
            case APPLICANT -> jdbc.queryForObject("SELECT trim(concat(first_name,' ',last_name)) FROM intern_profiles WHERE id=?",String.class,t.internId());
        };
        String snapshot = switch(type) {
            case INTERNSHIP -> jdbc.queryForObject("SELECT left(description,10000) FROM internships WHERE id=?",String.class,t.internshipId());
            case COMPANY -> jdbc.queryForObject("SELECT left(description,10000) FROM company_profiles WHERE id=?",String.class,t.companyId());
            case APPLICANT -> null; // Do not duplicate private CVs or application answers in the moderation queue.
        };
        jdbc.update("""
            INSERT INTO moderation_reports(id,reporter_user_id,target_type,target_id,internship_id,company_profile_id,intern_profile_id,reason,details,target_name_snapshot,content_snapshot)
            VALUES(?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT (reporter_user_id,target_type,target_id) WHERE status='PENDING' DO NOTHING
            """,UUID.randomUUID(),user,type.name(),targetId,t.internshipId(),t.companyId(),type==TargetType.APPLICANT?t.internId():null,reason.name(),details==null?"":details.strip(),name,snapshot);
    }
    @Transactional
    public void block(UUID user, UUID contextId) {
        boolean intern=isIntern(user);
        Target t=intern?listing(user,contextId):applicant(user,contextId,true);
        jdbc.update("INSERT INTO marketplace_blocks(id,intern_profile_id,company_profile_id,initiated_by) VALUES(?,?,?,?) ON CONFLICT DO NOTHING",
                UUID.randomUUID(),t.internId(),t.companyId(),intern?"INTERN":"COMPANY");
    }
    @Transactional
    public void hideListing(UUID user, UUID contextId) {
        Target t=listing(user,contextId);
        jdbc.update("INSERT INTO moderation_hidden_listings(id,intern_profile_id,internship_id) VALUES(?,?,?) ON CONFLICT DO NOTHING",UUID.randomUUID(),t.internId(),t.internshipId());
    }
    @Transactional(readOnly=true)
    public List<Block> blocks(UUID user) {
        if(isIntern(user)) return jdbc.query("""
            SELECT b.id,coalesce(c.company_name,'Company') AS name,'COMPANY' AS kind,b.created_at FROM marketplace_blocks b JOIN company_profiles c ON c.id=b.company_profile_id WHERE b.intern_profile_id=? AND b.initiated_by='INTERN'
            UNION ALL SELECT h.id,i.title,'INTERNSHIP',h.created_at FROM moderation_hidden_listings h JOIN internships i ON i.id=h.internship_id WHERE h.intern_profile_id=? ORDER BY created_at DESC
            """,(rs,n)->new Block(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getObject(4,OffsetDateTime.class)),intern(user),intern(user));
        return jdbc.query("SELECT b.id,coalesce(nullif(trim(concat(p.first_name,' ',p.last_name)),''),'Applicant'),b.created_at FROM marketplace_blocks b JOIN intern_profiles p ON p.id=b.intern_profile_id WHERE b.company_profile_id=? AND b.initiated_by='COMPANY' ORDER BY b.created_at DESC",
                (rs,n)->new Block(rs.getObject(1,UUID.class),rs.getString(2),"APPLICANT",rs.getObject(3,OffsetDateTime.class)),ownedCompany(user));
    }
    @Transactional
    public void unblock(UUID user, UUID blockId) {
        boolean intern=isIntern(user);
        if(intern) {
            UUID internId=intern(user);
            jdbc.update("DELETE FROM marketplace_blocks WHERE id=? AND intern_profile_id=? AND initiated_by='INTERN'",blockId,internId);
            jdbc.update("DELETE FROM moderation_hidden_listings WHERE id=? AND intern_profile_id=?",blockId,internId);
        }
        else jdbc.update("DELETE FROM marketplace_blocks WHERE id=? AND company_profile_id=? AND initiated_by='COMPANY'",blockId,ownedCompany(user));
    }
    @Transactional(readOnly=true)
    public List<Report> reports(String status, int offset) {
        if(!Set.of("PENDING","DISMISSED","ACTIONED").contains(status) || offset<0 || offset>1000000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid filter");
        return jdbc.query("""
            SELECT r.id,r.target_type,r.target_id,r.internship_id,
             r.target_name_snapshot,r.content_snapshot,
             r.reason,r.details,r.status,r.resolution,r.created_at,r.reviewed_at
            FROM moderation_reports r
            WHERE r.status=? ORDER BY r.created_at DESC,r.id LIMIT 50 OFFSET ?
            """,(rs,n)->new Report(rs.getObject(1,UUID.class),rs.getString(2),rs.getObject(3,UUID.class),rs.getObject(4,UUID.class),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getString(9),rs.getString(10),rs.getObject(11,OffsetDateTime.class),rs.getObject(12,OffsetDateTime.class)),status,offset);
    }
    @Transactional
    public void decide(UUID admin, UUID id, Decision decision) {
        var row=jdbc.queryForList("SELECT * FROM moderation_reports WHERE id=? FOR UPDATE",id).stream().findFirst().orElseThrow(this::missing);
        if(!"PENDING".equals(row.get("status"))) throw new ResponseStatusException(HttpStatus.CONFLICT,"Report already reviewed");
        String type=(String)row.get("target_type");
        if(decision==Decision.REMOVE_LISTING) {
            if(!"INTERNSHIP".equals(type)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Not a listing report");
            if(jdbc.update("UPDATE internships SET status='CLOSED',updated_at=now() WHERE id=?",row.get("internship_id"))==0) throw missing();
        } else if(decision==Decision.SUSPEND_TARGET) {
            if("APPLICANT".equals(type)) {
                if(jdbc.update("UPDATE users SET enabled=false,updated_at=now() WHERE role='INTERN' AND id=(SELECT user_id FROM intern_profiles WHERE id=?)",row.get("intern_profile_id"))==0) throw missing();
            } else {
                if(jdbc.update("UPDATE company_profiles SET approval_status='REJECTED',approval_reviewed_at=now(),updated_at=now() WHERE id=?",row.get("company_profile_id"))==0) throw missing();
                jdbc.update("UPDATE internships SET status='CLOSED',updated_at=now() WHERE company_profile_id=?",row.get("company_profile_id"));
            }
        }
        jdbc.update("UPDATE moderation_reports SET status=?,resolution=?,reviewed_by=?,reviewed_at=now() WHERE id=?",decision==Decision.DISMISS?"DISMISSED":"ACTIONED",decision.name(),admin,id);
    }
}
