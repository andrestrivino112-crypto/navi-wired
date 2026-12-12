import { useEffect, useRef, useState } from 'react';
import { useSession } from '../../app/providers/SessionProvider';
import PageHeader from '../../shared/components/PageHeader';
import Avatar from '../../shared/components/Avatar';
import Icon from '../../shared/components/Icon';
import EmptyState from '../../shared/components/EmptyState';
import Modal from '../../shared/components/Modal';
import FeedbackForm, { Field, SubmitButton } from '../../shared/components/FeedbackForm';
import { date } from '../../shared/utils/format';
import * as api from './api';
import PostReactions from './PostReactions';
import Pagination from '../../shared/components/Pagination';
import usePagedCollection from '../../shared/hooks/usePagedCollection';
import useDebouncedValue from '../../shared/hooks/useDebouncedValue';

export default function FeedPage() {
  const { user } = useSession();
  const [query, setQuery] = useState(''), [mine, setMine] = useState(false), [reaction, setReaction] = useState('todas'), [sort, setSort] = useState('id:desc');
  const settled = useDebouncedValue(query), [order, direction] = sort.split(':');
  const collection = usePagedCollection(api.listPostsPage, { buscar: settled, autorId: mine ? user.id : null, reaccion: reaction, orden: order, direccion: direction }, 10);
  const { items: posts, loading } = collection;
  const [text, setText] = useState(''),
    [editing, setEditing] = useState(null),
    [deleting, setDeleting] = useState(null);
  const [busy, setBusy] = useState(false),
    [operationError, setError] = useState(''),
    [notice, setNotice] = useState('');
  const field = useRef(null),
    alive = useRef(false);
  const error = operationError || collection.error;
  const load = collection.reload;
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);
  const cancel = () => {
    setEditing(null);
    setText('');
  };
  const updateReaction = (updated) => {
    if (!alive.current) return;
    collection.updateItem(updated);
  };
  const submit = async (event) => {
    event.preventDefault();
    if (busy || !text.trim()) return;
    setBusy(true);
    setError('');
    try {
      await api.savePost(editing, text);
      if (alive.current) {
        cancel();
        setNotice(editing ? 'Publicación actualizada.' : 'Tu publicación ya está en el muro.');
        await load();
      }
    } catch (e) {
      if (alive.current) setError(e.message);
    } finally {
      if (alive.current) setBusy(false);
    }
  };
  const destroy = async () => {
    setBusy(true);
    try {
      await api.deletePost(deleting.id);
      setDeleting(null);
      if (editing === deleting.id) cancel();
      setNotice('Publicación eliminada.');
      await load();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <section className="page scroll-page feed-page" id="window-feed">
      <PageHeader
        eyebrow="WIRED FEED / SEÑALES"
        title="Muro"
        action={
          <button className="secondary" disabled={collection.refreshing} onClick={load}>
            <Icon name="refresh" size={17} />
            Actualizar
          </button>
        }
      >
        Una idea, una novedad o una señal para toda la red.
      </PageHeader>
      <div className="feed-column">
        <FeedbackForm className="surface post-composer" id="post-form" onSubmit={submit}>
          <div className="post-heading">
            <Avatar alias={user.alias} src={user.avatarUrl} />
            <strong>@{user.alias}</strong>
            <span className="small-tag">{editing ? 'EDITANDO' : 'NUEVA PUBLICACIÓN'}</span>
          </div>
          <Field as="textarea" success=""
            ref={field}
            id="post-text"
            aria-label="Escribe una publicación"
            placeholder="¿Qué quieres compartir con la Wired?"
            value={text}
            maxLength={1200}
            rows={3}
            required
            onChange={(event) => setText(event.target.value)}
          />
          <div className="post-composer-actions">
            <small>{text.length} / 1200</small>
            {editing && (
              <button type="button" className="text-button" onClick={cancel}>
                Cancelar edición
              </button>
            )}
            <SubmitButton className="primary" busy={busy} disabled={!text.trim()}>
              <Icon name="send" size={17} />
              {busy ? 'Guardando…' : editing ? 'Guardar cambios' : 'Publicar'}
            </SubmitButton>
          </div>
        </FeedbackForm>
        <div className="query-controls">
          <label className="search-box"><Icon name="search" size={18} />
            <input aria-label="Buscar publicaciones" aria-describedby="feed-search-limit" placeholder="Buscar texto o autor…" value={query} onChange={(event) => setQuery(event.target.value)} maxLength={120} />
          </label>
          <label className="query-filter">Ordenar por
            <select aria-label="Orden del muro" value={sort} onChange={(event) => setSort(event.target.value)}>
              <option value="id:desc">Más recientes</option><option value="id:asc">Más antiguas</option>
              <option value="likes:desc">Más me gusta</option><option value="dislikes:desc">Más no me gusta</option>
            </select>
          </label>
          <label className="query-filter">Mis reacciones
            <select aria-label="Filtrar por mi reacción" value={reaction} onChange={(event) => setReaction(event.target.value)}>
              <option value="todas">Todas</option><option value="like">Me gustan</option><option value="dislike">No me gustan</option><option value="sin-reaccion">Sin mi reacción</option>
            </select>
          </label>
          <label className="checkbox-row"><input type="checkbox" checked={mine} onChange={(event) => setMine(event.target.checked)} />Solo mis publicaciones</label>
        </div>
        <small id="feed-search-limit" className="field-feedback" aria-live="polite">
          {query.length === 120 && 'Has alcanzado el límite de 120 caracteres de búsqueda.'}
        </small>
        <p className="notice" role="status">
          {notice}
        </p>
        <p className="form-error" role="alert">
          {error}
        </p>
        <div id="feed-list">
          {loading ? (
            <p className="loading-line">Abriendo el muro…</p>
          ) : !posts.length ? (
            <EmptyState icon="feed" title={query.trim() || mine || reaction !== 'todas' ? 'No hay publicaciones con estos filtros.' : 'Deja la primera señal.'}>
              {query.trim() || mine || reaction !== 'todas' ? 'Cambia los filtros para consultar otras publicaciones.' : 'Escribe arriba para compartir tu primera publicación.'}
            </EmptyState>
          ) : (
            posts.map((item) => (
              <article className="post surface" data-id={item.id} key={item.id}>
                <header className="post-heading">
                  <Avatar alias={item.alias} src={item.avatarUrl} />
                  <div>
                    <h2>@{item.alias}</h2>
                    <time>
                      {date(item.creadoEn)}
                      {item.editadoEn ? ' · editado' : ''}
                    </time>
                  </div>
                </header>
                <p>{item.contenido}</p>
                <footer className="post-footer">
                  <PostReactions post={item} onChange={updateReaction} disabled={busy} />
                  {item.usuarioId === user.id && (
                    <div className="post-actions">
                      <button
                        className="text-button"
                        onClick={() => {
                          setEditing(item.id);
                          setText(item.contenido);
                          field.current.focus();
                          field.current.scrollIntoView({ block: 'center', behavior: 'smooth' });
                        }}
                      >
                        <Icon name="edit" size={16} />
                        Editar
                      </button>
                      <button className="text-button" onClick={() => setDeleting(item)}>
                        <Icon name="trash" size={16} />
                        Eliminar
                      </button>
                    </div>
                  )}
                </footer>
              </article>
            ))
          )}
        </div>
        <Pagination collection={collection} label="publicaciones" />
      </div>
      {deleting && (
        <Modal title="¿Eliminar esta publicación?" onClose={() => setDeleting(null)}>
          <div className="modal-body">
            <p>Se quitará del muro. Esta acción no se puede deshacer.</p>
            <p className="form-error" role="alert">
              {error}
            </p>
            <div className="modal-actions">
              <button className="secondary" onClick={() => setDeleting(null)}>
                Conservar
              </button>
              <button className="danger" disabled={busy} onClick={destroy}>
                Eliminar publicación
              </button>
            </div>
          </div>
        </Modal>
      )}
    </section>
  );
}
