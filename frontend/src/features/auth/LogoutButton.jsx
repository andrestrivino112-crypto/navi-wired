import { useRef, useState } from 'react';
import { useSession } from '../../app/providers/SessionProvider';
import Icon from '../../shared/components/Icon';
import './logout.css';

export default function LogoutButton() {
  const { logout } = useSession();
  const pending = useRef(false);
  const [busy, setBusy] = useState(false), [error, setError] = useState('');
  const leave = async () => {
    if (pending.current) return;
    pending.current = true;
    setBusy(true);
    setError('');
    try {
      await logout();
    } catch (e) {
      setError(e.message);
    } finally {
      pending.current = false;
      setBusy(false);
    }
  };
  return (
    <div className="session-actions">
      <button type="button" className="secondary logout-button" disabled={busy} onClick={leave}>
        <Icon name="logout" size={17} />
        <span>{busy ? 'Saliendo…' : 'Cerrar sesión'}</span>
      </button>
      {error && (
        <div className="logout-error" role="alert">
          <p>{error}</p>
          <button type="button" className="text-button" onClick={() => setError('')}>Entendido</button>
        </div>
      )}
    </div>
  );
}
