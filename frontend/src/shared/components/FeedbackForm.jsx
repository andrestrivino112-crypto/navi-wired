import { createContext, useContext, useId, useLayoutEffect, useRef, useState } from 'react';

const Feedback = createContext({});
const Validity = createContext(false);
const keyOf = (field) => field.name || field.id;

function inspect(field) {
  const value = field.value;
  const text = field.name === 'password' ? value : value.trim();
  if (!text && field.required) return 'Completa este campo.';
  if (!text) return '';
  if (
    field.minLength > 0 &&
    field.minLength === field.maxLength &&
    value.length !== field.minLength
  )
    return field.dataset.patternHint || `Escribe exactamente ${field.minLength} caracteres.`;
  if (field.minLength > 0 && value.length < field.minLength)
    return `Escribe al menos ${field.minLength} caracteres.`;
  if (field.maxLength >= 0 && value.length > field.maxLength)
    return `Usa como máximo ${field.maxLength} caracteres.`;
  if (
    field.type === 'email' &&
    (field.validity.typeMismatch || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(text))
  )
    return 'Escribe un correo como nombre@ejemplo.com.';
  if (field.validity.patternMismatch) return field.dataset.patternHint || 'Revisa el formato.';
  return field.validity.valid ? '' : field.validationMessage;
}

const controls = (form) =>
  [...form.elements].filter((field) => field.willValidate && field.matches('input, textarea, select'));
const hasErrors = (form) =>
  controls(form).some((field) => inspect(field) || field.dataset.fieldError);

export default function FeedbackForm({ onSubmit, children, ...props }) {
  const [fields, setFields] = useState({});
  const [invalid, setInvalid] = useState(false);
  const form = useRef(null);
  const review = () => form.current && setInvalid(hasErrors(form.current));
  // Después de cada render: cubre valores iniciales, props que cambian y errores que llegan del servidor.
  useLayoutEffect(review);
  function inspectEvent(event) {
    const field = event.target;
    review();
    if (!field.hasAttribute('data-live-field') || !field.willValidate) return;
    const result = { value: field.value, error: inspect(field) };
    setFields((previous) => ({ ...previous, [keyOf(field)]: result }));
  }
  function submit(event) {
    event.preventDefault();
    const results = {};
    let firstInvalid;
    for (const field of controls(event.currentTarget)) {
      const error = inspect(field);
      results[keyOf(field)] = { value: field.value, error };
      if (error || field.dataset.fieldError) firstInvalid ??= field;
    }
    if (firstInvalid) {
      setFields(results);
      firstInvalid.focus();
      return;
    }
    setFields({});
    onSubmit(event);
  }
  return (
    <Feedback.Provider value={fields}>
      <Validity.Provider value={invalid}>
        <form
          {...props}
          ref={form}
          noValidate
          onInput={inspectEvent}
          onBlur={inspectEvent}
          onSubmit={submit}
        >
          {children}
        </form>
      </Validity.Provider>
    </Feedback.Provider>
  );
}

export function Field({
  as: Control = 'input',
  success = 'Formato válido.',
  fieldError = '',
  status = '',
  patternHint,
  wrapControl,
  ...props
}) {
  const messageId = useId();
  const result = useContext(Feedback)[props.name || props.id];
  const current = result && (props.value === undefined || props.value === result.value);
  const error = fieldError || (current && result.error);
  let message = error || status;
  if (!message && current && result.value.trim()) {
    message =
      props.maxLength > 0 && result.value.length === props.maxLength
        ? `Has alcanzado el límite de ${props.maxLength} caracteres.`
        : success;
  }
  const control = (
    <Control
      {...props}
      data-live-field=""
      data-field-error={fieldError || undefined}
      data-pattern-hint={patternHint}
      aria-invalid={error ? true : undefined}
      aria-describedby={[props['aria-describedby'], messageId].filter(Boolean).join(' ')}
    />
  );
  return (
    <>
      {wrapControl ? wrapControl(control) : control}
      <small
        id={messageId}
        className={'field-feedback' + (error ? ' field-error' : '')}
        aria-live={Control === 'textarea' && !error ? 'off' : 'polite'}
        aria-atomic="true"
      >
        {message || ''}
      </small>
    </>
  );
}

/** Botón de envío: queda deshabilitado mientras algún campo del formulario tenga un error. */
export function SubmitButton({ busy = false, disabled = false, title, children, ...props }) {
  const invalid = useContext(Validity);
  const blocked = invalid || busy || disabled;
  return (
    <button
      {...props}
      type="submit"
      disabled={blocked}
      title={invalid && !busy ? 'Corrige los campos marcados para continuar.' : title}
    >
      {children}
    </button>
  );
}
