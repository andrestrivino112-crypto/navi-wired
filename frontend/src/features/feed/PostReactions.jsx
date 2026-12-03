import { useRef, useState } from 'react';
import Icon from '../../shared/components/Icon';
import { reactToPost } from './api';
import './reactions.css';

export default function PostReactions({ post, onChange, disabled = false }) {
  const pending = useRef(false);
  const [busy, setBusy] = useState(false), [error, setError] = useState('');
  const react = async (type) => {
    if (pending.current || disabled) return;
    pending.current = true;
    setBusy(true);
    setError('');
    try {
      onChange(await reactToPost(post.id, post.miReaccion === type ? null : type));
    } catch (e) {
      setError(e.message);
    } finally {
      pending.current = false;
      setBusy(false);
    }
  };
  return (
    <div className="post-reaction-control" aria-busy={busy}>
      <div className="post-reactions" role="group" aria-label="Reacciones a la publicación">
        {[
          ['like', 'Me gusta', post.likes],
          ['dislike', 'No me gusta', post.dislikes],
        ].map(([type, label, count]) => (
          <button
            key={type}
            type="button"
            className={'secondary reaction-button reaction-' + type}
            aria-label={label + ': ' + count}
            aria-pressed={post.miReaccion === type}
            title={post.miReaccion === type ? 'Quitar mi reacción' : label}
            disabled={busy || disabled}
            onClick={() => react(type)}
          >
            <Icon name={type} size={17} />
            <span>{label}</span>
            <span className="reaction-count" aria-hidden="true">{count}</span>
          </button>
        ))}
      </div>
      <span className="sr-only" role="status">{busy ? 'Guardando reacción…' : ''}</span>
      {error && <p className="form-error reaction-error" role="alert">{error} Puedes volver a intentarlo.</p>}
    </div>
  );
}
