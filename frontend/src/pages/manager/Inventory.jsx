import { useEffect, useState } from 'react'
import { AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, ResponsiveContainer, ReferenceLine } from 'recharts'
import { Download, PackagePlus, AlertTriangle, Boxes, ShoppingCart } from 'lucide-react'
import { COLORS, gridProps, axisProps, tooltipProps, AreaGradient } from '../../components/chartTheme.jsx'
import client, { apiErrorMessage } from '../../api/client.js'
import { LoadingState, EmptyState, ErrorBox } from '../../components/StateViews.jsx'
import { Badge } from '../../components/ui.jsx'
import { formatDate } from '../../utils/format.js'

function DaysOfCoverBar({ days }) {
  const capped = Math.min(days, 14)
  const pct = (capped / 14) * 100
  const color = days < 3 ? 'var(--red)' : days < 7 ? 'var(--amber)' : 'var(--green)'
  return (
    <div className="cover-bar">
      <div className="cover-bar-track">
        <div style={{ width: `${pct}%`, background: color }} />
      </div>
      <span style={{ fontSize: 12, fontWeight: 650, color }}>{days >= 99 ? '14+' : days.toFixed(1)}d</span>
    </div>
  )
}

export default function Inventory() {
  const [items, setItems] = useState(null)
  const [forecast, setForecast] = useState(null)
  const [projection, setProjection] = useState(null)
  const [error, setError] = useState('')
  const [addQty, setAddQty] = useState({})
  const [savingId, setSavingId] = useState(null)
  const [selectedIngredient, setSelectedIngredient] = useState(null)
  const [exporting, setExporting] = useState(false)

  async function load() {
    setError('')
    try {
      const [invRes, forecastRes, projRes] = await Promise.all([
        client.get('/manager/inventory'),
        client.get('/manager/inventory/forecast'),
        client.get('/manager/inventory/projection')
      ])
      setItems(invRes.data)
      setForecast(forecastRes.data)
      setProjection(projRes.data)
      if (projRes.data.length > 0 && selectedIngredient === null) {
        setSelectedIngredient(projRes.data[0].id)
      }
    } catch (err) {
      setError(apiErrorMessage(err))
    }
  }

  useEffect(() => {
    load()
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [])

  async function addStock(id) {
    const qty = Number(addQty[id])
    if (!qty || qty <= 0) return
    setSavingId(id)
    try {
      await client.post(`/manager/inventory/${id}/add-stock`, { quantity: qty })
      setAddQty((prev) => ({ ...prev, [id]: '' }))
      await load()
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setSavingId(null)
    }
  }

  async function exportPurchaseList() {
    setExporting(true)
    try {
      const res = await client.get('/manager/inventory/purchase-list.csv', { responseType: 'blob' })
      const url = window.URL.createObjectURL(new Blob([res.data], { type: 'text/csv' }))
      const link = document.createElement('a')
      link.href = url
      link.setAttribute('download', 'purchase-list.csv')
      document.body.appendChild(link)
      link.click()
      link.remove()
      window.URL.revokeObjectURL(url)
    } catch (err) {
      setError(apiErrorMessage(err))
    } finally {
      setExporting(false)
    }
  }

  if (error && items === null) return <ErrorBox message={error} />
  if (items === null) return <LoadingState label="Loading inventory…" />

  const forecastById = (forecast || []).reduce((acc, f) => {
    acc[f.id] = f
    return acc
  }, {})
  const selectedProjection = (projection || []).find((p) => p.id === selectedIngredient)
  const selectedItem = items.find((i) => i.id === selectedIngredient)
  const lowCount = (forecast || []).filter((f) => f.belowReorderLevel).length
  const criticalCount = (forecast || []).filter((f) => f.daysOfCover < 3).length

  return (
    <div>
      <h1>Inventory</h1>
      <p className="page-subtitle">Current stock, restocking and the 7-day requirement based on predicted attendance.</p>
      {error && <ErrorBox message={error} />}

      <div className="kpi-row">
        <div className="kpi tone-sky">
          <div className="kpi-head"><div className="kpi-label">Ingredients tracked</div><div className="kpi-icon"><Boxes size={17} /></div></div>
          <div className="kpi-value">{items.length}</div>
        </div>
        <div className={`kpi ${lowCount ? 'tone-red' : 'tone-green'}`}>
          <div className="kpi-head"><div className="kpi-label">Below reorder level</div><div className="kpi-icon"><AlertTriangle size={17} /></div></div>
          <div className="kpi-value">{lowCount}</div>
          <div className="kpi-delta neutral">{lowCount ? 'Restock soon' : 'All stocked'}</div>
        </div>
        <div className="kpi tone-amber">
          <div className="kpi-head"><div className="kpi-label">Under 3 days of cover</div><div className="kpi-icon"><ShoppingCart size={17} /></div></div>
          <div className="kpi-value">{criticalCount}</div>
          <div className="kpi-delta neutral">Based on the 7-day forecast</div>
        </div>
      </div>

      <div className="form-actions" style={{ marginBottom: 16 }}>
        <button className="primary" disabled={exporting} onClick={exportPurchaseList}>
          <Download size={15} /> {exporting ? 'Preparing…' : 'Export purchase list'}
        </button>
      </div>

      {items.length === 0 ? (
        <EmptyState>No inventory items configured yet.</EmptyState>
      ) : (
        <div className="panel">
          <table>
            <thead>
              <tr>
                <th>Ingredient</th>
                <th className="num">Current stock</th>
                <th className="num">Reorder level</th>
                <th>Days of cover</th>
                <th className="num">Next 7 days need</th>
                <th className="num">Suggested reorder</th>
                <th>Add stock</th>
              </tr>
            </thead>
            <tbody>
              {items.map((item) => {
                const f = forecastById[item.id]
                return (
                  <tr
                    key={item.id}
                    onClick={() => setSelectedIngredient(item.id)}
                    style={{ cursor: 'pointer', background: item.id === selectedIngredient ? 'var(--accent-soft)' : undefined }}
                    title="Show 7-day projection"
                  >
                    <td style={{ fontWeight: 600 }}>
                      <span className="row">
                        {item.ingredient}
                        {f?.belowReorderLevel && <Badge tone="red">Low stock</Badge>}
                      </span>
                    </td>
                    <td className="num">{item.currentStock} {item.unit}</td>
                    <td className="num">{item.reorderLevel} {item.unit}</td>
                    <td>{f ? <DaysOfCoverBar days={f.daysOfCover} /> : '—'}</td>
                    <td className="num">{f ? `${f.next7DaysNeedKg} ${item.unit}` : '—'}</td>
                    <td className="num" style={{ color: f?.belowReorderLevel ? 'var(--red)' : undefined }}>
                      {f ? `${f.suggestedReorderKg} ${item.unit}` : '—'}
                    </td>
                    <td onClick={(e) => e.stopPropagation()}>
                      <div style={{ display: 'flex', gap: 6 }}>
                        <input
                          type="number" min="0" step="1" style={{ width: 80 }}
                          value={addQty[item.id] || ''}
                          onChange={(e) => setAddQty((prev) => ({ ...prev, [item.id]: e.target.value }))}
                        />
                        <button disabled={savingId === item.id} onClick={() => addStock(item.id)}>
                          <PackagePlus size={14} /> {savingId === item.id ? 'Adding…' : 'Add'}
                        </button>
                      </div>
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}

      {selectedProjection && (
        <div className="chart-panel">
          <div className="panel-header">
            <h2>7-day projected stock — {selectedProjection.ingredient}</h2>
            <span className="small muted">Click a row above to switch ingredient</span>
          </div>
          <ResponsiveContainer width="100%" height={240}>
            <AreaChart data={selectedProjection.projection.map((p) => ({ date: formatDate(p.date), stock: p.stock }))} margin={{ top: 16, right: 16, left: -4, bottom: 0 }}>
              {AreaGradient({ id: 'stockFill', color: COLORS.c2 })}
              <CartesianGrid {...gridProps} />
              <XAxis dataKey="date" {...axisProps} />
              <YAxis {...axisProps} unit={` ${selectedProjection.unit}`} width={70} />
              <Tooltip {...tooltipProps} formatter={(v) => [`${v} ${selectedProjection.unit}`, 'Projected stock']} />
              {selectedItem && (
                <ReferenceLine
                  y={selectedItem.reorderLevel}
                  stroke="var(--red)"
                  strokeDasharray="5 5"
                  label={{ value: `Reorder level · ${selectedItem.reorderLevel} ${selectedItem.unit}`, position: 'insideTopRight', fill: 'var(--red)', fontSize: 11, fontWeight: 600 }}
                />
              )}
              <Area type="monotone" dataKey="stock" stroke={COLORS.c2} strokeWidth={2.5} fill="url(#stockFill)" dot={{ r: 3, strokeWidth: 2, fill: 'var(--panel-solid)' }} animationDuration={1000} />
            </AreaChart>
          </ResponsiveContainer>
        </div>
      )}
    </div>
  )
}
