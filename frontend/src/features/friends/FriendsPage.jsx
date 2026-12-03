import { useState } from 'react';
import { useSession } from '../../app/providers/SessionProvider';
import { useFriends } from './FriendsProvider';
import { searchPeoplePage } from './api';
import Avatar from '../../shared/components/Avatar';
import Icon from '../../shared/components/Icon';
import EmptyState from '../../shared/components/EmptyState';
import PageHeader from '../../shared/components/PageHeader';
import Pagination from '../../shared/components/Pagination';
import usePagedCollection from '../../shared/hooks/usePagedCollection';
import useDebouncedValue from '../../shared/hooks/useDebouncedValue';
import './friends.css';
import { aliasFilterError } from './aliasFilter';

export default function FriendsPage({ navigate }) {
  const { user } = useSession(),
    network = useFriends();
  const [query, setQuery] = useState('');
  const [operationError, setError] = useState(''), [notice, setNotice] = useState('');
  const normalized = query.trim().replace(/^@/, '').toLowerCase();
  const settled = useDebouncedValue(normalized);
  const filterError = aliasFilterError(query);
  const collection = usePagedCollection(searchPeoplePage, { buscar: settled }, 12, !filterError && !aliasFilterError(settled));
  const { items: people } = collection;
  const loading = collection.loading || normalized !== settled;
  const error = operationError || collection.error;
  const accepted = network.friends.filter((f) => f.estado === 'aceptada');
  const incoming = network.friends.filter((f) => f.estado === 'pendiente' && !f.enviada);
  const outgoing = network.friends.filter((f) => f.estado === 'pendiente' && f.enviada);
  const action = async (operation, message) => {
    setError('');
    setNotice('');
    try {
      await operation();
      setNotice(message);
    } catch (e) {
      setError(e.message);
      if (e.status === 409) network.refresh();
    }
  };
  const copy = async () => {
    try {
      await navigator.clipboard.writeText('@' + user.alias);
      setNotice('Alias copiado. Compártelo para que puedan encontrarte.');
    } catch {
      setNotice('Tu alias es @' + user.alias + '. Puedes seleccionarlo y copiarlo.');
    }
  };
  const cardActions = (person) => {
    const friend = network.friends.find((f) => f.alias === person.alias),
      busy = network.pending.has(person.alias);
    if (friend?.estado === 'aceptada')
      return (
        <button className="secondary" onClick={() => navigate('chats/' + friend.id)}>
          <Icon name="chats" size={17} />
          Abrir chat
        </button>
      );
    if (friend?.estado === 'pendiente') {
      if (friend.enviada)
        return (
          <span className="request-state">
            <Icon name="check" size={16} />
            Solicitud enviada
          </span>
        );
      return (
        <button
          className="primary"
          disabled={busy}
          onClick={() =>
            action(
              () => network.answer(friend, 'aceptada'),
              'Amistad aceptada. Ya pueden conversar en Chats.',
            )
          }
        >
          <Icon name="check" size={17} />
          {busy ? 'Aceptando…' : 'Aceptar solicitud'}
        </button>
      );
    }
    return (
      <button
        className="primary send-request"
        disabled={busy}
        onClick={() =>
          action(
            () => network.request(person),
            `Solicitud enviada a @${person.alias}. Te avisaremos aquí cuando la acepte.`,
          )
        }
      >
        <Icon name="plus" size={17} />
        {busy ? 'Enviando…' : 'Enviar solicitud'}
      </button>
    );
  };
  return (
    <section className="page scroll-page friends-page" id="window-social">
      <PageHeader
        eyebrow="TU RED / CONEXIONES"
        title="Amigos"
        action={
          <button className="secondary" onClick={() => navigate('chats')}>
            <Icon name="chats" />
            Ir a mis chats
          </button>
        }
      >
        Encuentra a tu gente. Una solicitud, una nueva conexión.
      </PageHeader>
      <div className="surface benchmark-entry">
        <div><strong>Laboratorio de usuarios</strong><p>Compara los tiempos de respuesta de REST y Servlet.</p></div>
        <a id="open-benchmark" className="secondary" href="#/benchmark">Benchmark de usuarios ↗</a>
      </div>
      <div className="alias-strip">
        <Avatar alias={user.alias} src={user.avatarUrl} />
        <div>
          <span>Así te encuentran tus amigos</span>
          <strong>@{user.alias}</strong>
        </div>
        <button className="text-button" onClick={copy}>
          <Icon name="copy" size={17} />
          Copiar mi alias
        </button>
      </div>
      <p className="notice" role="status">
        {notice}
      </p>
      <p className="form-error" role="alert">
        {error || network.error}
      </p>
      <div className="friends-columns">
        <section className="discover-panel surface">
          <div className="section-title">
            <div>
              <h2>Encuentra personas</h2>
              <p>No necesitas conocer su alias para empezar.</p>
            </div>
            <span className="small-tag">DIRECTORIO WIRED</span>
          </div>
          <form
            className="search-form"
            id="people-search-form"
            onSubmit={(event) => {
              event.preventDefault();
              if (filterError) return;
              setError('');
              collection.reload();
            }}
          >
            <label className="search-box">
              <Icon name="search" />
              <input
                id="people-search"
                aria-invalid={Boolean(filterError)}
                aria-describedby="people-search-help"
                aria-label="Buscar personas por alias"
                placeholder="Buscar alias, por ejemplo @akira"
                value={query}
                maxLength={33}
                onChange={(event) => setQuery(event.target.value)}
              />
            </label>
            <button className="secondary" type="submit" disabled={Boolean(filterError)}>
              Buscar
            </button>
          </form>
          <p id="people-search-help" className="field-feedback field-error" aria-live="polite">{filterError}</p>
          {filterError ? null : loading ? (
            <p className="loading-line" role="status">
              Buscando personas en la Wired…
            </p>
          ) : error && !people.length ? (
            <button className="secondary" onClick={collection.reload}>
              Volver a intentar
            </button>
          ) : !people.length ? (
            <EmptyState
              icon="friends"
              title={normalized ? 'No encontramos ese alias.' : 'La red empieza contigo.'}
            >
              {normalized ? (
                'Prueba con una parte del alias. Solo aparecen cuentas registradas.'
              ) : (
                <>
                  Todavía no hay otras cuentas para agregar. Comparte tu alias{' '}
                  <strong>@{user.alias}</strong> e invita a alguien a crear una cuenta en NAVI.
                </>
              )}
            </EmptyState>
          ) : (
            <div className="people-grid" id="people-results">
              {people.map((person) => (
                <article className="person-card" key={person.id}>
                  <div className="person-identity">
                    <Avatar alias={person.alias} src={person.avatarUrl} size="lg" />
                    <div>
                      <h3>@{person.alias}</h3>
                      <p>{person.descripcion || 'Una nueva señal en la Wired.'}</p>
                    </div>
                  </div>
                  {cardActions(person)}
                </article>
              ))}
            </div>
          )}
          <Pagination collection={collection} label="personas" sizes={[12, 24, 48]} />
          <p className="hint">
            ¿No aparece alguien? Busca una parte de su alias. Para agregarlo debe tener una cuenta
            propia.
          </p>
        </section>
        <aside className="requests-panel surface" aria-label="Solicitudes de amistad">
          <div className="section-title">
            <h2>Solicitudes</h2>
            <span className="count">{incoming.length}</span>
          </div>
          <h3 className="list-label">Recibidas</h3>
          <div id="friend-requests">
            {!incoming.length && (
              <p className="muted compact-copy">
                Cuando alguien quiera agregarte, podrás aceptar aquí.
              </p>
            )}
            {incoming.map((friend) => (
              <article className="request-card" key={friend.id}>
                <div className="person-identity">
                  <Avatar alias={friend.alias} src={friend.avatarUrl} />
                  <div>
                    <strong>@{friend.alias}</strong>
                    <p>Quiere agregarte a su red.</p>
                  </div>
                </div>
                <div className="request-actions">
                  <button
                    className="primary"
                    disabled={network.pending.has(friend.alias)}
                    onClick={() =>
                      action(
                        () => network.answer(friend, 'aceptada'),
                        'Amistad aceptada. Abre Chats para saludar.',
                      )
                    }
                  >
                    <Icon name="check" size={16} />
                    Aceptar
                  </button>
                  <button
                    className="text-button"
                    disabled={network.pending.has(friend.alias)}
                    onClick={() =>
                      action(() => network.answer(friend, 'rechazada'), 'Solicitud rechazada.')
                    }
                  >
                    Rechazar
                  </button>
                </div>
              </article>
            ))}
          </div>
          <h3 className="list-label">
            Enviadas <span>{outgoing.length}</span>
          </h3>
          {!outgoing.length && (
            <p className="muted compact-copy">Tus solicitudes pendientes aparecerán aquí.</p>
          )}
          {outgoing.map((friend) => (
            <article className="sent-request" key={friend.id}>
              <Avatar alias={friend.alias} src={friend.avatarUrl} />
              <div>
                <strong>@{friend.alias}</strong>
                <small>Esperando aceptación</small>
              </div>
              <button
                className="text-button"
                disabled={network.pending.has(friend.alias)}
                onClick={() => action(() => network.remove(friend), 'Solicitud cancelada.')}
              >
                Cancelar
              </button>
            </article>
          ))}
        </aside>
      </div>
      <section className="accepted-section">
        <div className="section-title">
          <div>
            <h2>
              Mis amigos <span className="count">{accepted.length}</span>
            </h2>
            <p>Ya están en tu red. Abre una conversación cuando quieras.</p>
          </div>
        </div>
        {accepted.length ? (
          <div className="accepted-grid">
            {accepted.map((friend) => (
              <button
                className="accepted-friend surface"
                key={friend.id}
                onClick={() => navigate('chats/' + friend.id)}
              >
                <Avatar alias={friend.alias} src={friend.avatarUrl} />
                <span>
                  <strong>@{friend.alias}</strong>
                  <small>Abrir chat</small>
                </span>
                <Icon name="arrow" size={18} />
              </button>
            ))}
          </div>
        ) : (
          <p className="hint">Tus amigos aparecerán aquí en cuanto se acepte una solicitud.</p>
        )}
      </section>
    </section>
  );
}
