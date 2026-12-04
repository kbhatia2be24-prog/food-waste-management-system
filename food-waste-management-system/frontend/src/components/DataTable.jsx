import { useMemo, useState } from 'react'
import { ArrowUpDown, Download, Search } from 'lucide-react'
import { EmptyState } from './StateViews.jsx'

/**
 * columns: [{ key, label, render?(row), numeric?, sortValue?(row) }]
 * rows: array of plain objects
 */
export default function DataTable({ columns, rows, onRowClick, exportFilename, pageSize = 15, searchable = true }) {
  const [search, setSearch] = useState('')
  const [sortKey, setSortKey] = useState(null)
  const [sortDir, setSortDir] = useState('asc')
  const [page, setPage] = useState(0)

  const filtered = useMemo(() => {
    if (!search.trim()) return rows
    const q = search.toLowerCase()
    return rows.filter((row) => JSON.stringify(row).toLowerCase().includes(q))
  }, [rows, search])

  const sorted = useMemo(() => {
    if (!sortKey) return filtered
    const col = columns.find((c) => c.key === sortKey)
    const getValue = col?.sortValue || ((row) => row[sortKey])
    const copy = [...filtered]
    copy.sort((a, b) => {
      const av = getValue(a);
      const bv = getValue(b)
      if (av === bv) return 0
      const cmp = av > bv ? 1 : -1
      return sortDir === 'asc' ? cmp : -cmp
    })
    return copy
  }, [filtered, sortKey, sortDir, columns])

  const totalPages = Math.max(1, Math.ceil(sorted.length / pageSize))
  const pageRows = sorted.slice(page * pageSize, page * pageSize + pageSize)

  function toggleSort(key) {
    if (sortKey === key) {
      setSortDir((d) => (d === 'asc' ? 'desc' : 'asc'))
    } else {
      setSortKey(key)
      setSortDir('asc')
    }
    setPage(0)
  }

  function exportCsv() {
    const header = columns.map((c) => c.label).join(',')
    const lines = sorted.map((row) =>
      columns.map((c) => {
        const raw = c.render ? c.render(row) : row[c.key]
        const text = typeof raw === 'object' ? row[c.key] : raw
        const str = String(text ?? '')
        return str.includes(',') ? `"${str}"` : str
      }).join(',')
    )
    const csv = [header, ...lines].join('\n')
    const blob = new Blob([csv], { type: 'text/csv' })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `${exportFilename || 'export'}.csv`
    document.body.appendChild(link)
    link.click()
    link.remove()
    URL.revokeObjectURL(url)
  }

  return (
    <div>
      <div className="data-table-toolbar">
        {searchable && (
          <div className="data-table-search">
            <Search size={14} />
            <input placeholder="Search…" value={search} onChange={(e) => { setSearch(e.target.value); setPage(0) }} />
          </div>
        )}
        <span className="data-table-meta" style={{ marginLeft: searchable ? 0 : 'auto' }}>
          {sorted.length === rows.length ? `${rows.length} rows` : `${sorted.length} of ${rows.length} rows`}
        </span>
        {exportFilename && (
          <button onClick={exportCsv}>
            <Download size={14} />
            Export CSV
          </button>
        )}
      </div>

      {sorted.length === 0 ? (
        <EmptyState>No rows match your search.</EmptyState>
      ) : (
        <>
          <table>
            <thead>
              <tr>
                {columns.map((c) => (
                  <th key={c.key} className={c.numeric ? 'num' : ''} onClick={() => toggleSort(c.key)} style={{ cursor: 'pointer', userSelect: 'none', color: sortKey === c.key ? 'var(--accent)' : undefined }} aria-sort={sortKey === c.key ? (sortDir === 'asc' ? 'ascending' : 'descending') : 'none'}>
                    {c.label}
                    <ArrowUpDown size={11} style={{ marginLeft: 4, verticalAlign: -1, opacity: sortKey === c.key ? 1 : 0.35 }} />
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {pageRows.map((row, i) => (
                <tr key={row.id ?? i} onClick={onRowClick ? () => onRowClick(row) : undefined} style={onRowClick ? { cursor: 'pointer' } : undefined}>
                  {columns.map((c) => (
                    <td key={c.key} className={c.numeric ? 'num' : ''}>{c.render ? c.render(row) : row[c.key]}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
          {totalPages > 1 && (
            <div className="data-table-pagination">
              <button disabled={page === 0} onClick={() => setPage((p) => p - 1)}>Previous</button>
              <span>Page {page + 1} of {totalPages}</span>
              <button disabled={page >= totalPages - 1} onClick={() => setPage((p) => p + 1)}>Next</button>
            </div>
          )}
        </>
      )}
    </div>
  )
}
