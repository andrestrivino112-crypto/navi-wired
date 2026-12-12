import { useState } from 'react';
import Modal from '../../shared/components/Modal';
import FeedbackForm, { Field, SubmitButton } from '../../shared/components/FeedbackForm';
import { saveContact } from './api';

const CAMPOS = ['nombre', 'apellido', 'correo', 'telefono'];
const formatoTelefono = String.raw` *\+?[ .\(\)\-]*[0-9][0-9 .\(\)\-]*(?:(?:[Ee][Xx][Tt]\.?|[Xx]) *[0-9]+)? *`;
export default function ContactDialog({ contact, detail, onClose, onSaved }) {
  const [readonly, setReadonly] = useState(detail),
    [busy, setBusy] = useState(false),
    [error, setError] = useState('');
  const [serverErrors, setServerErrors] = useState({});
  const [telefono, setTelefono] = useState(contact.telefono || '');
  const submit = async (event) => {
    event.preventDefault();
    setBusy(true);
    setError('');
    const values = Object.fromEntries(new FormData(event.currentTarget));
    try {
      await saveContact(contact.id, values);
      onSaved();
    } catch (e) {
      // El back responde {mensaje, errores:{campo: mensaje}}: cada mensaje va en su campo.
      const porCampo = Object.fromEntries(
        Object.entries(e.errores || {}).filter(([campo]) => CAMPOS.includes(campo)),
      );
      if (Object.keys(porCampo).length) setServerErrors(porCampo);
      else if (e.status === 409) setServerErrors({ correo: e.message });
      else setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <Modal
      title={readonly ? 'Ficha de contacto' : contact.id ? 'Editar contacto' : 'Nuevo contacto'}
      onClose={onClose}
    >
      <FeedbackForm className="modal-body" id="contact-form" onSubmit={submit}>
        <p className="hint">
          {contact.id
            ? 'Registro / ' + contact.id + ' · Origen: ' + (contact.origenNombre || 'NAVI') +
              (contact.codigoExterno ? ' (' + contact.codigoExterno + ')' : '')
            : 'Nombre, apellido y correo son obligatorios.'}
        </p>
        <div className="form-grid">
          {[
            ['nombre', 'Nombre', 80],
            ['apellido', 'Apellido', 80],
            ['correo', 'Correo electrónico', 120],
            ['telefono', 'Teléfono', 20],
          ].map(([name, label, max]) => (
            <label key={name}>
              {label}
              {name === 'telefono' && <small> · opcional</small>}
              <Field
                name={name}
                aria-label={label}
                type={name === 'correo' ? 'email' : name === 'telefono' ? 'tel' : 'text'}
                defaultValue={name === 'telefono' ? undefined : contact[name] || ''}
                value={name === 'telefono' ? telefono : undefined}
                fieldError={serverErrors[name] || ''}
                onChange={(event) => {
                  setServerErrors(({ [name]: _resuelto, ...resto }) => resto);
                  if (name === 'telefono') setTelefono(event.target.value);
                }}
                pattern={
                  name === 'telefono' && telefono !== contact.telefono ? formatoTelefono : undefined
                }
                patternHint="Usa números, espacios, paréntesis o guiones. Puedes empezar con + y añadir una extensión con ext."
                maxLength={max}
                readOnly={readonly}
                required={name !== 'telefono'}
              />
            </label>
          ))}
        </div>
        <p className="form-error" role="alert">
          {error}
        </p>
        <div className="modal-actions">
          <button type="button" className="secondary" onClick={onClose}>
            Cerrar
          </button>
          {readonly ? (
            <button
              key="edit"
              id="contact-edit"
              type="button"
              className="primary"
              onClick={() => setReadonly(false)}
            >
              Editar contacto
            </button>
          ) : (
            <SubmitButton key="save" id="contact-save" className="primary" busy={busy}>
              {busy ? 'Guardando…' : 'Guardar contacto'}
            </SubmitButton>
          )}
        </div>
      </FeedbackForm>
    </Modal>
  );
}
