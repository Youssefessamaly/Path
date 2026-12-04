package com.internplatform.pathconnect;

/** Self-contained, client-friendly transactional email: no external images, remote fonts,
 *  tracking pixels, or other third-party resources. No acceptance link yet — the company
 *  portal/app surface for accepting a PATH Connect invite doesn't exist until a later phase,
 *  so this points the recipient there by name rather than inventing a token-based link flow
 *  ahead of its UI. */
final class RepresentativeInviteEmailTemplate {

    private RepresentativeInviteEmailTemplate() {
    }

    static String plainText(String companyName) {
        return "PATH | PATH Connect invitation\n\n"
                + companyName + " has invited you to join PATH Connect as a company representative.\n\n"
                + "As a representative, you can offer career guidance to PATH Plus students who request it — "
                + "you choose when to accept, decline, or respond, and your personal contact details are never "
                + "shared without your action.\n\n"
                + "Sign in to the PATH company portal and open PATH Connect to accept or decline this invitation.\n\n"
                + "If you weren't expecting this, you can safely ignore this email.\n\n"
                + "PATH Support | path.app.support@gmail.com";
    }

    static String html(String companyName) {
        return """
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>PATH Connect invitation</title>
                </head>
                <body style="margin:0;padding:0;background-color:#FAF8F4;color:#16213A;font-family:Arial,Helvetica,sans-serif;">
                  <table role="presentation" cellpadding="0" cellspacing="0" border="0" width="100%" style="width:100%;background-color:#FAF8F4;">
                    <tr><td align="center" style="padding:32px 14px 36px;">
                      <table role="presentation" cellpadding="0" cellspacing="0" border="0" width="100%" style="width:100%;max-width:540px;">
                        <tr><td style="background-color:#0D4A43;border-radius:22px 22px 0 0;padding:27px 28px 26px;">
                          <span style="font-family:Arial,Helvetica,sans-serif;font-weight:800;font-size:27px;letter-spacing:2px;color:#FFFFFF;">PATH</span>
                          <span style="display:block;margin-top:8px;font-size:12px;letter-spacing:2px;color:#C7E8E2;font-weight:bold;">PATH CONNECT</span>
                        </td></tr>
                        <tr><td style="background-color:#FFFFFF;border:1px solid #E6E2D8;border-top:0;border-radius:0 0 22px 22px;padding:32px 24px 28px;">
                          <h1 style="margin:0 0 13px;font-size:24px;line-height:1.3;color:#16213A;font-weight:750;">You've been invited to represent {{COMPANY_NAME}}</h1>
                          <p style="margin:0 0 20px;font-size:15px;line-height:1.7;color:#5B6472;">
                            As a representative, you can offer career guidance to PATH Plus students who request it.
                            You choose when to accept, decline, or respond, and your personal contact details are
                            never shared without your action.
                          </p>
                          <p style="margin:0 0 20px;font-size:15px;line-height:1.7;color:#5B6472;">
                            Sign in to the PATH company portal and open <strong>PATH Connect</strong> to accept or decline.
                          </p>
                          <p style="margin:25px 0 0;font-size:13px;line-height:1.7;color:#5B6472;">
                            Weren't expecting this? You can safely ignore this email.
                          </p>
                        </td></tr>
                        <tr><td align="center" style="padding:23px 8px 0;">
                          <p style="margin:0;font-size:12px;line-height:1.6;color:#5B6472;">PATH Support | path.app.support@gmail.com</p>
                        </td></tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.replace("{{COMPANY_NAME}}", companyName);
    }
}
