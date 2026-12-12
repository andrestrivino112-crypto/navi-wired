import { useEffect, useState } from 'react';
import { useSession } from '../../app/providers/SessionProvider';
import Icon from '../../shared/components/Icon';
import WiredBackdrop from '../../shared/components/WiredBackdrop';
import FeedbackForm, { Field, SubmitButton } from '../../shared/components/FeedbackForm';
import { comprobarFormato, verificarCedula } from './cedula';
export default function AuthPage() {
  const session = useSession();
  const [register, setRegister] = useState(location.hash.includes('registro'));
  const [reto, setReto] = useState(null);
  const [numero, setNumero] = useState('');
  const [formato, setFormato] = useState(null);
  const completa = /^[0-9]{10}$/.test(numero);
  const comprobado = formato?.numero === numero ? formato : null;
  useEffect(() => {
    if (!register || !completa || !session.ready) return;
    const controller = new AbortController();
    const timer = setTimeout(async () => {
      try {
        const valida = await comprobarFormato(numero, controller.signal);
        if (!controller.signal.aborted) setFormato({ numero, valida });
      } catch {
        if (!controller.signal.aborted) setFormato({ numero, sinConexion: true });
      }
    }, 250);
    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [register, completa, numero, session.ready]);
  let estadoCedula = '';
  if (completa) {
    if (reto || comprobado?.valida) estadoCedula = 'Provincia y dígito verificador válidos.';
    else if (comprobado?.sinConexion)
      estadoCedula = 'Comprobación pendiente. Pulsa Verificar cédula para reintentar.';
    else estadoCedula = 'Comprobando la cédula…';
  }
  const [visible, setVisible] = useState(false),
    [busy, setBusy] = useState(false),
    [error, setError] = useState('');
  const necesitaCedula = register && !reto;
  const accion = necesitaCedula ? 'Verificar cédula' : register ? 'Crear cuenta' : 'Iniciar sesión';
  const changeMode = (mode) => {
    if (mode === register) return;
    setRegister(mode);
    setReto(null);
    setNumero('');
    setFormato(null);
    setVisible(false);
    setError('');
  };
  const submit = async (event) => {
    event.preventDefault();
    setBusy(true);
    setError('');
    const { alias, correo, password, cedula, respuesta } = Object.fromEntries(
      new FormData(event.currentTarget),
    );
    try {
      if (necesitaCedula) {
        setReto(await verificarCedula(cedula));
      } else if (register) {
        await session.authenticate('registro', {
          alias,
          correo,
          password,
          retoId: reto.id,
          respuesta,
        });
      } else {
        await session.authenticate('login', { correo, password });
      }
    } catch (e) {
      if (necesitaCedula && e.status === 403) await session.refresh();
      setReto(null);
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  return (
    <main className="auth-screen" id="login-screen">
      <WiredBackdrop />
      <section className="auth-art">
        <div className="auth-edition">
          NAVI WIRED <span>PERSONAL NETWORK / 01</span>
        </div>
        <div className="auth-orbit">
          <img src="/assets/icons/copland-eye.svg" alt="" />
          <i />
          <i />
        </div>
        <div>
          <span className="eyebrow">UNA SEÑAL AL OTRO LADO</span>
          <h1>
            Tu gente.
            <br />
            Tu espacio en
            <br />
            <em>la Wired.</em>
          </h1>
          <p>
            Encuentra amigos, comparte una foto
            <br />y deja que tu voz llegue más lejos.
          </p>
        </div>
        <small>COPLAND BLUE / ESTABLISHING CONNECTION</small>
      </section>
      <section className="auth-side">
        <div className="auth-card surface">
          <div className="chrome">
            <Icon name="echo" size={16} />
            <span>Acceso a la Wired</span>
            <i className="status-light" />
          </div>
          <div className="auth-body">
            <span className="eyebrow">BIENVENIDO A NAVI</span>
            <h2>{register ? 'Crea tu cuenta.' : 'Vuelve a conectar.'}</h2>
            <p className="muted">
              {register
                ? 'Tu alias es lo que tus amigos usarán para encontrarte.'
                : 'Entra a tus conversaciones y continúa donde lo dejaste.'}
            </p>
            <div className="segmented">
              <button
                id="login-tab"
                disabled={busy}
                aria-pressed={!register}
                onClick={() => changeMode(false)}
              >
                Iniciar sesión
              </button>
              <button
                id="register-tab"
                disabled={busy}
                aria-pressed={register}
                onClick={() => changeMode(true)}
              >
                Crear cuenta
              </button>
            </div>
            <FeedbackForm key={register ? 'registro' : 'login'} id="auth-form" onSubmit={submit}>
              {register && (
                <label>
                  Alias
                  <Field
                    id="auth-alias"
                    aria-label="Alias"
                    name="alias"
                    autoComplete="nickname"
                    placeholder="tu_alias"
                    minLength={3}
                    maxLength={32}
                    pattern="[a-zA-Z0-9_.\-]{3,32}"
                    patternHint="Usa letras, números, puntos, guiones o guiones bajos."
                    success="Formato de alias válido."
                    required
                  />
                  <small>3–32 letras, números, puntos o guiones.</small>
                </label>
              )}
              <label>
                Correo electrónico
                <Field
                  name="correo"
                  aria-label="Correo electrónico"
                  type="email"
                  autoComplete="username"
                  maxLength={120}
                  placeholder="tu@correo.com"
                  required
                />
              </label>
              <label htmlFor="auth-password">Contraseña</label>
              <Field
                id="auth-password"
                name="password"
                type={visible ? 'text' : 'password'}
                autoComplete={register ? 'new-password' : 'current-password'}
                minLength={register ? 8 : 1}
                maxLength={128}
                placeholder={register ? 'Mínimo 8 caracteres' : 'Tu contraseña'}
                required
                success="Longitud válida."
                wrapControl={(input) => (
                  <div className="password-field">
                    {input}
                    <button
                      id="password-toggle"
                      type="button"
                      aria-pressed={visible}
                      onClick={() => setVisible(!visible)}
                    >
                      {visible ? 'Ocultar' : 'Mostrar'}
                    </button>
                  </div>
                )}
              />
              {register && (
                <label>
                  Cédula ecuatoriana
                  <Field
                    name="cedula"
                    aria-label="Cédula ecuatoriana"
                    type="text"
                    inputMode="numeric"
                    pattern="[0-9]{10}"
                    minLength={10}
                    maxLength={10}
                    autoComplete="off"
                    required
                    value={numero}
                    patternHint="Usa exactamente 10 dígitos, sin espacios ni guiones."
                    fieldError={
                      !reto && comprobado?.valida === false
                        ? 'Revisa el código de provincia y el dígito verificador.'
                        : ''
                    }
                    status={estadoCedula}
                    success=""
                    readOnly={busy}
                    onChange={(event) => {
                      setNumero(event.target.value);
                      setFormato(null);
                      setReto(null);
                      setError('');
                    }}
                    aria-describedby="cedula-ayuda"
                  />
                  <small id="cedula-ayuda">
                    10 dígitos. NAVI comprueba el número sin guardarlo.
                  </small>
                </label>
              )}
              {register && reto && (
                <label>
                  {reto.pregunta}
                  <Field
                    name="respuesta"
                    aria-label={reto.pregunta}
                    type="text"
                    inputMode="numeric"
                    pattern="[0-9]{1,2}"
                    maxLength={2}
                    patternHint="Escribe la respuesta con uno o dos dígitos."
                    success="Respuesta lista para comprobar."
                    autoComplete="off"
                    autoFocus
                    required
                  />
                </label>
              )}
              <p className="form-error" role="alert">
                {error || session.error}
              </p>
              {session.error && (
                <button type="button" className="text-button" onClick={session.refresh}>
                  Reintentar conexión
                </button>
              )}
              <SubmitButton
                id="auth-submit"
                className="primary wide"
                busy={busy}
                disabled={!session.ready}
              >
                {busy
                  ? 'Procesando…'
                  : !session.ready && !session.error
                    ? 'Preparando conexión…'
                    : accion}
                <Icon name="arrow" size={18} />
              </SubmitButton>
            </FeedbackForm>
            <p className="auth-foot">
              <span className="status-light" /> Tu cuenta y tus conversaciones se guardan.
            </p>
          </div>
        </div>
        <p className="auth-caption">close the world. open the next.</p>
      </section>
    </main>
  );
}
