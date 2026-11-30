/** Shared pager for any admin list backed by a Spring Page<T> — zero-based page index, matching
 *  what every admin list endpoint accepts and returns (see lib/api.ts's Page<T>). */
export function Pagination({
  page,
  totalPages,
  totalElements,
  onPageChange,
}: {
  page: number
  totalPages: number
  totalElements: number
  onPageChange: (nextPage: number) => void
}) {
  if (totalElements === 0) {
    return null
  }

  return (
    <div className="pagination">
      <span className="pagination-info">
        Page {page + 1} of {Math.max(totalPages, 1)} · {totalElements} total
      </span>
      <div className="pagination-controls">
        <button
          type="button"
          className="btn btn-secondary"
          disabled={page <= 0}
          onClick={() => onPageChange(page - 1)}
        >
          Previous
        </button>
        <button
          type="button"
          className="btn btn-secondary"
          disabled={page + 1 >= totalPages}
          onClick={() => onPageChange(page + 1)}
        >
          Next
        </button>
      </div>
    </div>
  )
}
