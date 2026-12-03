import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useSession } from '../../app/providers/SessionProvider';
import Icon from '../../shared/components/Icon';
import MessageContent from '../../shared/components/MessageContent';
import Modal from '../../shared/components/Modal';
import FeedbackForm, { Field } from '../../shared/components/FeedbackForm';
import { date } from '../../shared/utils/format';
import * as api from './api';
import './echo.css';

export default function EchoPage() {
  const { user } = useSession();
  const [state, setState] = useState({ mensajes: [], memoria: {}, modo: '', modelo: '' }),
    [text, setText] = useState('');
  const [loading, setLoading] = useState(true),
    [sending, setSending] = useState(false),
    [elapsed, setElapsed] = useState(0),
    [error, setError] = useState(''),
    [confirm, setConfirm] = useState(false);
  const alive = useRef(false),
    history = useRef(null),
    field = useRef(null),
    follow = useRef(true),
    timer = useRef(null),
    busy = useRef(false);
  const load = async () => {
    try {
      const result = await api.getEcho();
      if (alive.current) {
        setState(result);
        setError('');
      }
    } catch (e) {
      if (alive.current) setError(e.message);
    } finally {
      if (alive.current) setLoading(false);
    }
  };
  useEffect(() => {
    alive.current = true;
    load();
    return () => {
      alive.current = false;
      clearInterval(timer.current);
    };
  }, []);
  useLayoutEffect(() => {
    if (follow.current && history.current) history.current.scrollTop = history.current.scrollHeight;
  }, [state.mensajes]);
  const send = async (event) => {
    event.preventDefault();
    if (busy.current || !text.trim()) return;
    busy.current = true;
    setSending(true);
    setElapsed(0);
    setError('');
    const started = Date.now();
    timer.current = setInterval(() => setElapsed(Math.floor((Date.now() - started) / 1000)), 1000);
    try {
      const messages = await api.sendEcho(text);
      if (!alive.current) return;
      follow.current = true;
      setState((previous) => ({ ...previous, mensajes: [...previous.mensajes, ...messages] }));
      setText('');
      const result = await api.getEcho();
      if (alive.current) setState(result);
    } catch (e) {
      if (alive.current) setError(e.message + ' Tu texto sigue aquí para reintentar.');
    } finally {
      clearInterval(timer.current);
      busy.current = false;
      if (alive.current) {
        setSending(false);
        requestAnimationFrame(() => field.current?.focus());
      }
    }
  };
  const clear = async () => {
    if (busy.current) return;
    busy.current = true;
    setSending(true);
    try {
      await api.clearEcho();
      setConfirm(false);
      setText('');
      follow.current = true;
      await load();
    } catch (e) {
      setError(e.message);
    } finally {
      busy.current = false;
      setSending(false);
    }
  };
  const last = state.mensajes.findLast((message) => message.rol === 'assistant');
  const mode =
    state.modo === 'reglas'
      ? 'Bot de reglas · Modo ligero'
      : last?.proveedor === 'reglas'
        ? 'Última respuesta por reglas · Ollama configurado'
        : 'IA local · ' + state.modelo;
  const labels = {
    nombre: 'Nombre',
    estudios: 'Estudios',
    intereses: 'Intereses',
    objetivo: 'Objetivo',
  };
  return (
    <section className="echo-page surface" id="window-chat">
      <header className="echo-heading">
        <img src="/assets/icons/copland-eye.svg" width="43" height="43" alt="" />
        <div>
          <h1>
            Echo <span className="small-tag">ASISTENTE PERSONAL</span>
          </h1>
          <p id="chat-mode">{mode}</p>
        </div>
        <button className="text-button" disabled={sending} onClick={load}>
          <Icon name="refresh" size={17} />
          <span>Actualizar</span>
        </button>
        <button className="text-button" disabled={sending} onClick={() => setConfirm(true)}>
          Borrar chat
        </button>
      </header>
      <details className="memory-panel">
        <summary>
          Memoria de esta conversación <span>{Object.keys(state.memoria).length} datos</span>
        </summary>
        {Object.keys(state.memoria).length ? (
          <dl>
            {Object.entries(state.memoria).map(([key, value]) => (
              <div key={key}>
                <dt>{labels[key] || key}</dt>
                <dd>{value}</dd>
              </div>
            ))}
          </dl>
        ) : (
          <p>Echo guarda datos explícitos que compartes, como tu nombre o tus estudios.</p>
        )}
      </details>
      <div
        className="echo-history"
        id="chat-history"
        ref={history}
        tabIndex={0}
        aria-label="Conversación con Echo"
        aria-busy={sending || loading}
        onScroll={() => {
          const node = history.current;
          follow.current = node.scrollHeight - node.scrollTop - node.clientHeight < 90;
        }}
      >
        {loading ? (
          <p className="loading-line" role="status">
            Recuperando tu conversación…
          </p>
        ) : !state.mensajes.length ? (
          <div className="echo-welcome">
            <Icon name="echo" size={40} />
            <h2>Hola. Soy Echo.</h2>
            <p>
              Podemos explorar una idea, resolver una duda
              <br />o aprender algo juntos.
            </p>
            <div className="echo-suggestions">
              {[
                'Explícame una interfaz en Java',
                'Ayúdame a organizar mi semana',
                '¿Qué puedes hacer?',
              ].map((prompt) => (
                <button
                  className="secondary"
                  key={prompt}
                  onClick={() => {
                    setText(prompt);
                    field.current.focus();
                  }}
                >
                  {prompt}
                </button>
              ))}
            </div>
          </div>
        ) : (
          state.mensajes.map((message) => (
            <article className={'message ' + message.rol} key={message.id}>
              <div className="message-meta">
                <strong>
                  {message.rol === 'user'
                    ? '@' + user.alias
                    : 'ECHO / ' + (message.proveedor === 'ollama' ? 'IA LOCAL' : 'REGLAS')}
                </strong>
                <time>{date(message.creadoEn)}</time>
              </div>
              <MessageContent text={message.contenido} role={message.rol} />
              {message.aviso && <p className="message-warning">{message.aviso}</p>}
            </article>
          ))
        )}
      </div>
      {sending && (
        <p className="echo-pending" role="status">
          Echo está preparando tu respuesta… {elapsed > 0 && `${elapsed} s`}
          {elapsed >= 20 && ' · La primera respuesta puede tardar un poco más.'}
        </p>
      )}
      {error && (
        <p className="form-error chat-error" role="alert">
          {error}
        </p>
      )}
      <FeedbackForm className="echo-composer" id="chat-form" onSubmit={send}>
        <div className="composer-field">
        <Field as="textarea" required success={`${text.length} / 4000`}
          ref={field}
          id="chat-text"
          aria-label="Mensaje para Echo"
          placeholder="Pregúntale algo a Echo…"
          value={text}
          maxLength={4000}
          readOnly={sending}
          onChange={(event) => setText(event.target.value)}
          onKeyDown={(event) => {
            if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
              event.preventDefault();
              event.currentTarget.form.requestSubmit();
            }
          }}
        />
        </div>
        <button className="primary" disabled={sending || !text.trim()}>
          <Icon name="send" size={19} />
          <span>Enviar</span>
        </button>
      </FeedbackForm>
      {confirm && (
        <Modal title="¿Borrar tu conversación con Echo?" onClose={() => setConfirm(false)}>
          <div className="modal-body">
            <p>
              Se eliminarán tus mensajes y los datos que Echo recuerda de ti. Esta acción no se
              puede deshacer.
            </p>
            <div className="modal-actions">
              <button className="secondary" onClick={() => setConfirm(false)}>
                Conservar
              </button>
              <button className="danger" disabled={sending} onClick={clear}>
                Borrar chat
              </button>
            </div>
          </div>
        </Modal>
      )}
    </section>
  );
}
