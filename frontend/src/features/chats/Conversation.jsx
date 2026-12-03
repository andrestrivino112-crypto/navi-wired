import { useLayoutEffect, useRef, useState } from 'react';
import { useSession } from '../../app/providers/SessionProvider';
import { useFriends } from '../friends/FriendsProvider';
import useConversation from './hooks/useConversation';
import Avatar from '../../shared/components/Avatar';
import Icon from '../../shared/components/Icon';
import Modal from '../../shared/components/Modal';
import MessageBubble from './MessageBubble';
import MessageComposer from './MessageComposer';

export default function Conversation({ friend, navigate }) {
  const { user } = useSession(),
    network = useFriends();
  const chat = useConversation(friend.id, user.id, network.refresh);
  const [editing, setEditing] = useState(null),
    [photo, setPhoto] = useState(null),
    [removing, setRemoving] = useState(false),
    [error, setError] = useState('');
  const history = useRef(null),
    follow = useRef(true),
    anchor = useRef(null);
  const scrollBottom = () => {
    if (history.current && follow.current) history.current.scrollTop = history.current.scrollHeight;
  };
  useLayoutEffect(() => {
    const node = history.current;
    if (anchor.current) {
      node.scrollTop = anchor.current.top + node.scrollHeight - anchor.current.height;
      anchor.current = null;
    } else scrollBottom();
  }, [chat.messages]);
  const older = async () => {
    anchor.current = { height: history.current.scrollHeight, top: history.current.scrollTop };
    await chat.older();
  };
  const sent = (message) => {
    follow.current = true;
    chat.merge([message]);
    network.refresh();
  };
  const remove = async () => {
    setError('');
    try {
      await network.remove(friend);
      setRemoving(false);
    } catch (e) {
      setError(e.message);
    }
  };
  return (
    <div className="conversation" id="dm-conversation">
      <header className="conversation-heading">
        <button
          className="icon-button mobile-back"
          aria-label="Volver a mis chats"
          onClick={() => navigate('chats')}
        >
          <Icon name="back" />
        </button>
        <Avatar alias={friend.alias} src={friend.avatarUrl} />
        <div>
          <h2>@{friend.alias}</h2>
          <p>
            {friend.estado === 'aceptada'
              ? 'Conversación privada · Amigos en la Wired'
              : 'Historial guardado · Amistad pendiente o inactiva'}
          </p>
        </div>
        {friend.estado === 'aceptada' && (
          <button className="text-button remove-friend" onClick={() => setRemoving(true)}>
            Quitar amistad
          </button>
        )}
      </header>
      <div
        className="dm-history"
        id="dm-history"
        tabIndex={0}
        aria-label={'Historial con @' + friend.alias}
        aria-busy={chat.loading}
        ref={history}
        onScroll={() => {
          const node = history.current;
          follow.current = node.scrollHeight - node.scrollTop - node.clientHeight < 90;
        }}
      >
        {chat.hasOlder && (
          <button className="secondary older-messages" disabled={chat.olderBusy} onClick={older}>
            {chat.olderBusy ? 'Cargando…' : 'Cargar mensajes anteriores'}
          </button>
        )}
        <p className="conversation-privacy">
          Esta conversación solo está disponible para ustedes dos.
        </p>
        {chat.loading && (
          <p className="loading-line" role="status">
            Abriendo conversación…
          </p>
        )}
        {!chat.loading && !chat.messages.length && !chat.error && (
          <div className="first-message">
            <Icon name="chats" size={28} />
            <h3>Una conversación empieza con un hola.</h3>
            <p>Escribe a @{friend.alias} o comparte tu primera foto.</p>
          </div>
        )}
        <div id="dm-messages">
          {chat.messages.map((message) => (
            <MessageBubble
              key={message.id}
              message={message}
              mine={message.emisorId === user.id}
              canEdit={friend.estado === 'aceptada'}
              onEdit={setEditing}
              onPhoto={setPhoto}
              onMediaLoad={scrollBottom}
            />
          ))}
        </div>
      </div>
      {chat.error && (
        <p className="form-error chat-error" role="alert">
          {chat.error}
        </p>
      )}
      <MessageComposer
        friend={friend}
        editing={editing}
        cancelEdit={() => setEditing(null)}
        onSent={sent}
      />
      {photo && (
        <Modal title="Foto compartida" className="photo-modal" onClose={() => setPhoto(null)}>
          <img src={photo} alt="Foto de la conversación" />
        </Modal>
      )}
      {removing && (
        <Modal title={'¿Quitar a @' + friend.alias + '?'} onClose={() => setRemoving(false)}>
          <div className="modal-body">
            <p>
              El historial se conserva, pero tendrán que aceptar una nueva solicitud para volver a
              enviarse mensajes.
            </p>
            <p className="form-error" role="alert">
              {error}
            </p>
            <div className="modal-actions">
              <button className="secondary" onClick={() => setRemoving(false)}>
                Conservar amistad
              </button>
              <button
                className="danger"
                disabled={network.pending.has(friend.alias)}
                onClick={remove}
              >
                Quitar amistad
              </button>
            </div>
          </div>
        </Modal>
      )}
    </div>
  );
}
