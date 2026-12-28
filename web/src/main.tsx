import { StrictMode, useMemo, useState } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App';
import { httpClient } from './api';
import { demoClient } from './demo';
import './styles.css';

const DEMO = import.meta.env.VITE_DEMO === 'true';

function Root() {
  const [token, setToken] = useState('');
  const [draft, setDraft] = useState('');
  const [down, setDown] = useState(false);
  const demo = useMemo(() => demoClient(), []);
  const live = useMemo(() => httpClient(() => token), [token]);

  return (
    <>
      <header>
        {DEMO ? (
          <>
            <p><strong>Simulated data.</strong> This demo runs in your browser. No Java backend or database is behind it.</p>
            <label><input type="checkbox" checked={down} onChange={(e) => { demo.outage = e.target.checked; setDown(e.target.checked); }} /> Simulate an outage, then press Refresh</label>
            <p><a href="https://github.com/gerardrecinto/rx-event-platform">Source code and docs</a></p>
          </>
        ) : (
          <form onSubmit={(e) => { e.preventDefault(); setToken(draft.trim()); }}>
            <label>Access token <input type="password" value={draft} onChange={(e) => setDraft(e.target.value)} /></label>
            <button type="submit">Use token</button>
          </form>
        )}
      </header>
      <App client={DEMO ? demo : live} />
    </>
  );
}

createRoot(document.getElementById('root')!).render(<StrictMode><Root /></StrictMode>);
