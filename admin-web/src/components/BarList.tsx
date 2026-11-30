/** A horizontal-bar ranked list — used for "most required skills" and "top companies" on the
 *  Analytics page. No chart library needed, matches this app's existing convention. */
export function BarList({
  items,
}: {
  items: { label: string; value: number }[]
}) {
  if (items.length === 0) {
    return <p className="text-secondary">No data yet.</p>
  }

  const maxValue = Math.max(...items.map((item) => item.value), 1)

  return (
    <div className="bar-list">
      {items.map((item, index) => (
        <div className="bar-list-row" key={`${item.label}-${index}`}>
          <span className="bar-list-label">{item.label}</span>
          <div className="bar-list-track">
            <div className="bar-list-fill" style={{ width: `${(item.value / maxValue) * 100}%` }} />
          </div>
          <span className="bar-list-value">{item.value.toLocaleString('en-US')}</span>
        </div>
      ))}
    </div>
  )
}
