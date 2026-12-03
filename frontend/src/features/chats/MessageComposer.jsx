import { useEffect, useRef, useState } from 'react';
import Icon from '../../shared/components/Icon';
import FeedbackForm, { Field } from '../../shared/components/FeedbackForm';
import useVoiceRecorder from './hooks/useVoiceRecorder';
import * as api from './api';

function AttachmentPreview({ attachment, busy, onDiscard, onSend }) {
  const [url, setUrl] = useState('');
  useEffect(() => {
    const value = URL.createObjectURL(attachment.file);
    setUrl(value);
    return () => URL.revokeObjectURL(value);
  }, [attachment]);
  return (
    <div className="attachment-preview" id="dm-attachment">
      <div className="preview-media" id="dm-preview">
        {attachment.kind === 'foto' ? (
          <img src={url} alt="Vista previa de la foto" />
        ) : (
          <audio controls src={url} />
        )}
      </div>
      <div>
        <strong>
          {attachment.kind === 'foto' ? 'Tu foto está lista' : 'Escucha tu nota antes de enviarla'}
        </strong>
        <small>{attachment.name}</small>
        <div className="request-actions">
          <button
            id="send-attachment"
            type="button"
            className="primary"
            disabled={busy}
            onClick={onSend}
          >
            <Icon name="send" size={17} />
            {busy ? 'Enviando…' : attachment.kind === 'foto' ? 'Enviar foto' : 'Enviar nota de voz'}
          </button>
          <button type="button" className="secondary" disabled={busy} onClick={onDiscard}>
            Descartar
          </button>
        </div>
      </div>
    </div>
  );
}
export default function MessageComposer({ friend, editing, cancelEdit, onSent }) {
  const [text, setText] = useState(''),
    [busy, setBusy] = useState(false),
    [error, setError] = useState('');
  const [attachment, setAttachment] = useState(null);
  const field = useRef(null),
    photo = useRef(null),
    audio = useRef(null),
    alive = useRef(false),
    sending = useRef(false);
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);
  useEffect(() => {
    setText(editing?.contenido || '');
    if (editing) field.current?.focus();
  }, [editing]);
  const ready = (file, kind, name) => {
    if (!file.size || file.size > (kind === 'foto' ? 5 : 8) * 1024 * 1024) {
      setError(`Elige un archivo de hasta ${kind === 'foto' ? 5 : 8} MiB.`);
      return;
    }
    const mime = file.type.split(';')[0];
    if (
      !(
        kind === 'foto'
          ? ['image/png', 'image/jpeg']
          : ['audio/webm', 'audio/ogg', 'audio/mp4', 'audio/x-m4a', 'audio/wav', 'audio/x-wav']
      ).includes(mime)
    ) {
      setError(
        kind === 'foto' ? 'Elige una foto PNG o JPEG.' : 'Elige audio WebM, OGG, M4A o WAV.',
      );
      return;
    }
    setError('');
    setAttachment({ file, kind, name });
  };
  const recorder = useVoiceRecorder(
    (blob) => ready(blob, 'voz', 'Nota de voz · máximo 60 segundos'),
    setError,
  );
  const accepted = friend.estado === 'aceptada';
  useEffect(() => {
    if (!accepted) {
      recorder.cancel();
      setAttachment(null);
    }
  }, [accepted, recorder.cancel]);
  const send = async (event) => {
    event?.preventDefault();
    if (sending.current || !accepted || (!attachment && !text.trim())) return;
    sending.current = true;
    setBusy(true);
    setError('');
    try {
      const message = attachment
        ? await api.sendFile(friend.id, attachment.file, attachment.kind)
        : editing
          ? await api.editText(editing.id, text)
          : await api.sendText(friend.id, text);
      if (!alive.current) return;
      if (attachment) setAttachment(null);
      else {
        setText('');
        cancelEdit();
      }
      onSent(message);
    } catch (e) {
      if (alive.current) setError(e.message);
    } finally {
      sending.current = false;
      if (alive.current) {
        setBusy(false);
        field.current?.focus();
      }
    }
  };
  return (
    <div className="composer-container">
      {error && (
        <p className="form-error composer-error" role="alert">
          {error}
        </p>
      )}
      {!accepted ? (
        <div className="archive-notice">
          El historial se conserva. Para volver a escribir, deben aceptar una nueva solicitud en
          Amigos.
        </div>
      ) : recorder.recording || recorder.requesting ? (
        <div className="recording-panel" id="dm-recording">
          <span className="record-light" />
          <div>
            <strong>
              {recorder.requesting ? 'Esperando permiso del micrófono…' : 'Grabando tu voz'}
            </strong>
            <span>{recorder.seconds} / 60 segundos</span>
          </div>
          {recorder.recording && (
            <button id="stop-recording" className="primary" onClick={recorder.stop}>
              Terminar y escuchar
            </button>
          )}
          <button className="text-button" onClick={recorder.cancel}>
            Cancelar
          </button>
        </div>
      ) : attachment ? (
        <AttachmentPreview
          attachment={attachment}
          busy={busy}
          onDiscard={() => setAttachment(null)}
          onSend={send}
        />
      ) : (
        <FeedbackForm id="dm-form" className="message-composer" onSubmit={send}>
          {editing && (
            <div className="editing-notice">
              <Icon name="edit" size={16} />
              <span>Editando tu mensaje</span>
              <button className="text-button" type="button" onClick={cancelEdit}>
                Cancelar edición
              </button>
            </div>
          )}
          <div className="composer-tools">
            <input
              ref={photo}
              className="sr-only"
              type="file"
              accept="image/png,image/jpeg"
              id="dm-photo"
              tabIndex={-1}
              onChange={(event) => {
                const file = event.target.files[0];
                event.target.value = '';
                if (file) ready(file, 'foto', file.name);
              }}
            />
            <input
              ref={audio}
              className="sr-only"
              type="file"
              accept="audio/webm,audio/ogg,audio/mp4,audio/x-m4a,audio/wav,audio/x-wav"
              id="dm-audio"
              tabIndex={-1}
              onChange={(event) => {
                const file = event.target.files[0];
                event.target.value = '';
                if (file) ready(file, 'voz', file.name);
              }}
            />
            <button
              type="button"
              className="tool-button"
              disabled={busy}
              onClick={() => photo.current.click()}
            >
              <Icon name="photo" size={18} />
              Foto
            </button>
            <button
              id="record-voice"
              type="button"
              className="tool-button"
              disabled={busy}
              onClick={() => {
                setError('');
                recorder.start();
              }}
            >
              <Icon name="mic" size={18} />
              Grabar voz
            </button>
            <button
              type="button"
              className="tool-button"
              disabled={busy}
              onClick={() => audio.current.click()}
            >
              <Icon name="upload" size={18} />
              Subir audio
            </button>
            <span>Solo ustedes dos</span>
          </div>
          <div className="composer-input">
            <div className="composer-field">
            <Field as="textarea" required success={`${text.length} / 4000`}
              ref={field}
              id="dm-text"
              aria-label="Escribe un mensaje"
              placeholder="Escribe un mensaje…"
              maxLength={4000}
              value={text}
              disabled={busy}
              onChange={(event) => setText(event.target.value)}
              onKeyDown={(event) => {
                if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) {
                  event.preventDefault();
                  event.currentTarget.form.requestSubmit();
                }
              }}
            />
            </div>
            <button id="dm-send" className="primary" disabled={busy || !text.trim()}>
              <Icon name="send" size={19} />
              <span>{busy ? 'Enviando…' : editing ? 'Guardar' : 'Enviar'}</span>
            </button>
          </div>
        </FeedbackForm>
      )}
    </div>
  );
}
