import { useState } from 'react';
import { useFriends } from '../friends/FriendsProvider';
import Avatar from '../../shared/components/Avatar';
import Icon from '../../shared/components/Icon';
import EmptyState from '../../shared/components/EmptyState';
import { time } from '../../shared/utils/format';
import Conversation from './Conversation';
import './chats.css';

export default function ChatsPage({ selectedId, navigate }) {
  const network = useFriends(),
    [query, setQuery] = useState('');
  const conversations = network.friends.filter((f) => f.estado === 'aceptada' || f.ultimoMensaje);
  const filtered = conversations.filter((f) =>
    f.alias.toLowerCase().includes(query.toLowerCase().replace(/^@/, '')),
  );
  const selected = conversations.find((f) => f.id === selectedId);
  return (
    <section
      className={'chats-page surface' + (selectedId ? ' has-conversation' : '')}
      id="window-chats"
    >
      <aside className="chat-list-pane" aria-label="Mis conversaciones">
        <header className="chat-list-heading">
          <div>
            <span className="eyebrow">PERSONAL CONNECTIONS</span>
            <h1>
              Chats <span className="count">{conversations.length}</span>
            </h1>
          </div>
          <button
            className="icon-button"
            aria-label="Agregar amigos"
            title="Agregar amigos"
            onClick={() => navigate('amigos')}
          >
            <Icon name="friends" />
          </button>
        </header>
        <label className="search-box chat-search">
          <Icon name="search" size={18} />
          <input
            aria-label="Buscar en mis chats"
            placeholder="Buscar conversación…"
            value={query}
            onChange={(event) => setQuery(event.target.value)}
          />
        </label>
        <div className="chat-list" id="friends-list">
          {network.loading && (
            <p className="loading-line" role="status">
              Buscando tus conversaciones…
            </p>
          )}
          {network.error && (
            <div className="list-error">
              <p className="form-error" role="alert">
                {network.error}
              </p>
              <button className="secondary" onClick={network.refresh}>
                Reintentar
              </button>
            </div>
          )}
          {!network.loading && !conversations.length && (
            <div className="list-empty">
              <Icon name="chats" size={30} />
              <h2>Tus chats van aquí.</h2>
              <p>Agrega a alguien y acepta su solicitud para empezar a conversar.</p>
              <button className="primary" onClick={() => navigate('amigos')}>
                <Icon name="plus" size={17} />
                Encontrar amigos
              </button>
            </div>
          )}
          {!!conversations.length && !filtered.length && (
            <p className="hint">No hay conversaciones con ese alias.</p>
          )}
          {filtered.map((friend) => (
            <button
              type="button"
              key={friend.id}
              className={'chat-row' + (selectedId === friend.id ? ' selected' : '')}
              aria-current={selectedId === friend.id ? 'true' : undefined}
              onClick={() => navigate('chats/' + friend.id)}
            >
              <Avatar alias={friend.alias} src={friend.avatarUrl} />
              <span className="chat-row-content">
                <span>
                  <strong>@{friend.alias}</strong>
                  {friend.ultimoMensaje && <time>{time(friend.actualizadoEn)}</time>}
                </span>
                <span className="chat-snippet">
                  {friend.estado !== 'aceptada' ? 'Historial · ' : ''}
                  {friend.ultimoMensaje || 'Di hola. Tu conversación está lista.'}
                </span>
              </span>
              {friend.sinLeer > 0 && (
                <span className="unread-count" aria-label={friend.sinLeer + ' sin leer'}>
                  {friend.sinLeer > 99 ? '99+' : friend.sinLeer}
                </span>
              )}
            </button>
          ))}
        </div>
        <footer className="chat-list-footer">
          <span className="status-light" />
          Tus conversaciones se guardan en tu cuenta.
        </footer>
      </aside>
      <div className="conversation-pane">
        {selected ? (
          <Conversation friend={selected} key={selected.id} navigate={navigate} />
        ) : selectedId && !network.loading ? (
          <div className="missing-conversation">
            <button className="text-button" onClick={() => navigate('chats')}>
              <Icon name="back" />
              Volver a Chats
            </button>
            <EmptyState title="Esta conversación todavía no está disponible.">
              Comprueba que la solicitud de amistad haya sido aceptada.
              <button className="secondary" onClick={() => navigate('amigos')}>
                Ver mis amigos
              </button>
            </EmptyState>
          </div>
        ) : (
          <EmptyState
            title="Una conexión, una conversación."
            action={
              <button className="secondary" onClick={() => navigate('amigos')}>
                <Icon name="friends" size={18} />
                Agregar amigos
              </button>
            }
          >
            <p>
              Elige un chat de la lista para abrirlo.
              <br />
              Aquí viven tus mensajes, fotos y notas de voz.
            </p>
            <span className="wired-wordmark">YOU ARE CONNECTED</span>
          </EmptyState>
        )}
      </div>
    </section>
  );
}
