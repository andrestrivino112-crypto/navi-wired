import { memo } from 'react';
import { date } from '../../shared/utils/format';
import Icon from '../../shared/components/Icon';
function MessageBubble({ message, mine, canEdit, onEdit, onPhoto, onMediaLoad }) {
  return (
    <article className={'dm-message' + (mine ? ' mine' : '')} data-message-id={message.id}>
      <div className="dm-meta">
        <span>{mine ? 'Tú' : '@' + message.alias}</span>
        <time dateTime={message.creadoEn}>
          {date(message.creadoEn)}
          {message.editadoEn ? ' · editado' : ''}
        </time>
      </div>
      {message.tipo === 'texto' ? (
        <p>{message.contenido}</p>
      ) : message.tipo === 'foto' ? (
        <button
          className="message-photo"
          type="button"
          aria-label="Ampliar foto"
          onClick={() => onPhoto(message.archivoUrl)}
        >
          <img
            src={message.archivoUrl}
            alt={'Foto enviada por ' + (mine ? 'ti' : '@' + message.alias)}
            loading="lazy"
            onLoad={onMediaLoad}
          />
        </button>
      ) : (
        <div className="voice-message">
          <audio controls preload="metadata" src={message.archivoUrl} />
          <small>Nota de voz · {Math.ceil(message.duracionMs / 1000)} s</small>
        </div>
      )}
      {mine && (
        <div className="dm-message-actions">
          <small className={message.leidoEn ? 'read-state' : ''}>
            <Icon name="check" size={13} />
            {message.leidoEn ? 'Leído' : 'Enviado'}
          </small>
          {canEdit && message.tipo === 'texto' && (
            <button type="button" className="text-button" onClick={() => onEdit(message)}>
              Editar
            </button>
          )}
        </div>
      )}
    </article>
  );
}
export default memo(MessageBubble);
