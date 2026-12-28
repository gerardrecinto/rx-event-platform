import { FormEvent, useCallback, useEffect, useRef, useState } from 'react';
import { Audit, Client, Page, Prescription, Stats, Status, STATUSES } from './api';

const label = (s: string) => s.charAt(0) + s.slice(1).toLowerCase().replaceAll('_', ' ');

export default function App({ client }: { client: Client }) {
  const [q, setQ] = useState('');
  const [status, setStatus] = useState<Status | ''>('');
  const [page, setPage] = useState(0);
  const [data, setData] = useState<Page | null>(null);
  const [stats, setStats] = useState<Stats | null>(null);
  const [error, setError] = useState('');
  const [selected, setSelected] = useState<Prescription | null>(null);
  const latest = useRef(0);

  const load = useCallback(async () => {
    const mine = ++latest.current;
    setError('');
    try {
      const [rows, totals] = await Promise.all([client.list(q, status, page), client.stats()]);
      // A slow, older response must not overwrite a newer one.
      if (mine !== latest.current) return;
      setData(rows);
      setStats(totals);
    } catch (e) {
      if (mine !== latest.current) return;
      setData(null);
      setStats(null);
      setError((e as Error).message);
    }
  }, [client, q, status, page]);

  useEffect(() => { void load(); }, [load]);

  const pages = data ? Math.max(1, Math.ceil(data.total / data.size)) : 1;
  const total = stats ? STATUSES.reduce((n, s) => n + stats[s], 0) : 0;

  return (
    <main>
      <h1>Prescription events</h1>

      <section aria-labelledby="summary">
        <h2 id="summary">Processing status</h2>
        {stats ? (
          <ul className="bars">
            {STATUSES.map((s) => (
              <li key={s}>
                <span>{label(s)}: <strong>{stats[s]}</strong></span>
                <span className={`bar ${s}`} style={{ width: `${total ? (100 * stats[s]) / total : 0}%` }} aria-hidden="true" />
              </li>
            ))}
          </ul>
        ) : !error && <p>Loading totals</p>}
      </section>

      <NewForm client={client} onDone={load} />

      <section aria-labelledby="list">
        <h2 id="list">Prescriptions</h2>
        <form className="filters" role="search" onSubmit={(e) => { e.preventDefault(); void load(); }}>
          <label>Search member or NDC
            <input value={q} maxLength={20} onChange={(e) => { setQ(e.target.value); setPage(0); }} />
          </label>
          <label>Status
            <select value={status} onChange={(e) => { setStatus(e.target.value as Status | ''); setPage(0); }}>
              <option value="">All</option>
              {STATUSES.map((s) => <option key={s} value={s}>{label(s)}</option>)}
            </select>
          </label>
          <button type="submit">Refresh</button>
        </form>

        {error && <p role="alert" className="error">{error}</p>}
        {!error && !data && <p role="status">Loading prescriptions</p>}
        {data && data.total === 0 && <p role="status">No prescriptions match.</p>}
        {data && data.total > 0 && (
          <>
            <div className="scroll" tabIndex={0} role="region" aria-label="Prescription table">
              <table>
                <caption>{data.total} matching, newest first</caption>
                <thead>
                  <tr><th scope="col">Member</th><th scope="col">NDC</th><th scope="col">Qty / days</th>
                    <th scope="col">Status</th><th scope="col">Reason</th><th scope="col">Audit</th></tr>
                </thead>
                <tbody>
                  {data.items.map((p) => (
                    <tr key={p.id}>
                      <th scope="row">{p.member}</th>
                      <td>{p.ndc}</td>
                      <td>{p.quantity} / {p.daysSupply}</td>
                      <td><span className={`tag ${p.status}`}>{label(p.status)}</span></td>
                      <td>{p.reason ? label(p.reason) : 'Waiting'}</td>
                      <td><button onClick={() => setSelected(p)} aria-label={`Audit trail for ${p.member}, NDC ${p.ndc}`}>View</button></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <nav aria-label="Pages">
              <button disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</button>
              <span aria-live="polite">Page {page + 1} of {pages}</span>
              <button disabled={page + 1 >= pages} onClick={() => setPage(page + 1)}>Next</button>
            </nav>
          </>
        )}
      </section>

      {selected && <AuditPanel key={selected.id} client={client} rx={selected} onClose={() => setSelected(null)} />}
    </main>
  );
}

function AuditPanel({ client, rx, onClose }: { client: Client; rx: Prescription; onClose: () => void }) {
  const [entries, setEntries] = useState<Audit[] | null>(null);
  const [error, setError] = useState('');
  const heading = useRef<HTMLHeadingElement>(null);
  const opener = useRef(document.activeElement as HTMLElement | null);

  useEffect(() => {
    heading.current?.focus();
    client.audit(rx.id).then(setEntries, (e: Error) => setError(e.message));
  }, [client, rx.id]);

  const close = () => { onClose(); opener.current?.focus(); };

  return (
    <section aria-labelledby="audit" className="panel" onKeyDown={(e) => e.key === 'Escape' && close()}>
      <h2 id="audit" ref={heading} tabIndex={-1}>Audit trail for {rx.member}</h2>
      {error && <p role="alert" className="error">{error}</p>}
      {!error && !entries && <p role="status">Loading audit trail</p>}
      {entries?.length === 0 && <p role="status">No decision recorded yet.</p>}
      <ul>
        {entries?.map((a) => (
          <li key={a.eventId}>
            {label(a.outcome)}: {label(a.reason)} at <time dateTime={a.recordedAt}>{new Date(a.recordedAt).toLocaleString()}</time>
            <br /><small>Correlation id {a.correlationId}</small>
          </li>
        ))}
      </ul>
      <button onClick={close}>Close audit trail</button>
    </section>
  );
}

const FIELDS = [
  { name: 'memberId', label: 'Member id', hint: 'SYN- and 6 digits', pattern: /^SYN-\d{6}$/, initial: 'SYN-123456' },
  { name: 'ndc', label: 'NDC', hint: '11 digits', pattern: /^\d{11}$/, initial: '00000000001' },
  { name: 'quantity', label: 'Quantity', hint: '1 to 1000', pattern: /^([1-9]\d{0,2}|1000)$/, initial: '30' },
  { name: 'daysSupply', label: 'Days supply', hint: '1 to 365', pattern: /^([1-9]\d?|[12]\d\d|3[0-5]\d|36[0-5])$/, initial: '30' },
] as const;
type Name = (typeof FIELDS)[number]['name'];

function NewForm({ client, onDone }: { client: Client; onDone: () => Promise<void> }) {
  const [values, setValues] = useState(Object.fromEntries(FIELDS.map((f) => [f.name, f.initial])) as Record<Name, string>);
  const [invalid, setInvalid] = useState<Name[]>([]);
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  // One key per distinct request, so retrying after a timeout cannot create a duplicate.
  const key = useRef<string>(crypto.randomUUID());

  async function send(e: FormEvent<HTMLFormElement>) {
    e.preventDefault();
    const bad = FIELDS.filter((f) => !f.pattern.test(values[f.name])).map((f) => f.name);
    setInvalid(bad);
    setMessage('');
    if (bad.length) {
      (e.currentTarget.elements.namedItem(bad[0]) as HTMLInputElement).focus();
      return;
    }
    setBusy(true);
    try {
      await client.submit({
        memberId: values.memberId, ndc: values.ndc,
        quantity: Number(values.quantity), daysSupply: Number(values.daysSupply),
      }, key.current);
      key.current = crypto.randomUUID();
      setMessage('Submitted.');
      await onDone();
    } catch (err) {
      setMessage((err as Error).message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <section aria-labelledby="new">
      <h2 id="new">Submit a synthetic prescription</h2>
      <form className="filters" onSubmit={send} noValidate>
        {FIELDS.map((f) => {
          const bad = invalid.includes(f.name);
          return (
            <div key={f.name}>
              <label htmlFor={f.name}>{f.label}</label>
              <input id={f.name} name={f.name} value={values[f.name]} aria-invalid={bad} aria-describedby={`${f.name}-hint`}
                onChange={(e) => { setValues({ ...values, [f.name]: e.target.value }); key.current = crypto.randomUUID(); }} />
              <small id={`${f.name}-hint`} className={bad ? 'error' : ''}>{bad ? `Enter ${f.hint}` : f.hint}</small>
            </div>
          );
        })}
        <button type="submit" disabled={busy}>Submit</button>
      </form>
      <p role="status">{message}</p>
    </section>
  );
}
