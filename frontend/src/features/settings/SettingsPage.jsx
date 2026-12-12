import { useEffect, useRef, useState } from 'react';
import { useSession } from '../../app/providers/SessionProvider';
import PageHeader from '../../shared/components/PageHeader';
import Avatar from '../../shared/components/Avatar';
import Icon from '../../shared/components/Icon';
import FeedbackForm, { Field, SubmitButton } from '../../shared/components/FeedbackForm';
import * as api from './api';

export default function SettingsPage() {
  const { user, updateUser, logout } = useSession();
  const [description, setDescription] = useState(user.descripcion),
    [preferences, setPreferences] = useState({
      ...user.preferencias,
      acento: user.preferencias.acento === 'violeta' ? 'azul' : user.preferencias.acento,
    });
  const [busy, setBusy] = useState(false),
    [mediaBusy, setMediaBusy] = useState(false),
    [error, setError] = useState(''),
    [notice, setNotice] = useState('');
  const [imageError, setImageError] = useState({});
  const savedPreferences = {
    ...user.preferencias,
    acento: user.preferencias.acento === 'violeta' ? 'azul' : user.preferencias.acento,
  };
  const preferencesChanged = Object.keys(preferences).some(key => preferences[key] !== savedPreferences[key]);
  const alive = useRef(false),
    uploading = useRef(false);
  useEffect(() => {
    alive.current = true;
    return () => {
      alive.current = false;
    };
  }, []);
  const save = async (operation, message) => {
    if (busy) return;
    setBusy(true);
    setError('');
    setNotice('');
    try {
      const result = await operation();
      if (alive.current) {
        updateUser(result);
        setNotice(message);
      }
    } catch (e) {
      if (alive.current) setError(e.message);
    } finally {
      if (alive.current) setBusy(false);
    }
  };
  const image = async (type, file, deleting = false) => {
    if (uploading.current) return;
    if (
      !deleting &&
      (!['image/png', 'image/jpeg'].includes(file.type) ||
        !file.size ||
        file.size > (type === 'avatar' ? 2 : 5) * 1024 * 1024)
    ) {
      setImageError(previous => ({ ...previous, [type]: `Elige un PNG o JPEG de hasta ${type === 'avatar' ? 2 : 5} MiB.` }));
      return;
    }
    uploading.current = true;
    setImageError(previous => ({ ...previous, [type]: '' }));
    setMediaBusy(true);
    setError('');
    setNotice('');
    try {
      const result = deleting ? await api.deleteImage(type) : await api.uploadImage(type, file);
      if (alive.current) {
        updateUser(result);
        setNotice(deleting ? 'Imagen eliminada.' : 'Imagen guardada en tu perfil.');
      }
    } catch (e) {
      if (alive.current) setImageError(previous => ({ ...previous, [type]: e.message }));
    } finally {
      uploading.current = false;
      if (alive.current) setMediaBusy(false);
    }
  };
  return (
    <section className="page scroll-page settings-page" id="window-settings">
      <PageHeader eyebrow="PERSONAL NODE / PREFERENCIAS" title="Tu perfil y tu entorno">
        Tu identidad en la Wired, a tu manera.
      </PageHeader>
      <p className="notice" role="status">
        {notice}
      </p>
      <p className="form-error" role="alert">
        {error}
      </p>
      <div className="settings-grid">
        <section className="surface settings-block">
          <h2>Foto y banner</h2>
          <div className="profile-preview">
            <div className="profile-banner">
              {user.bannerUrl ? (
                <img src={user.bannerUrl} alt="Tu banner" />
              ) : (
                <span>YOUR PERSONAL CONNECTION</span>
              )}
            </div>
            <div className="profile-identity">
              <Avatar alias={user.alias} src={user.avatarUrl} size="xl" />
              <strong>@{user.alias}</strong>
              <p>{user.descripcion || 'Una señal en la red.'}</p>
            </div>
          </div>
          <div className="image-actions">
            {[
              ['avatar', 'Cambiar foto', 2],
              ['banner', 'Cambiar banner', 5],
            ].map(([type, label, limit]) => (
              <div key={type}>
                <label className="file-button secondary">
                  <Icon name="photo" size={17} />
                  {label}
                  <input
                    id={type + '-file'}
                    type="file"
                    accept="image/png,image/jpeg"
                    aria-invalid={Boolean(imageError[type])}
                    aria-describedby={type + '-details ' + type + '-error'}
                    disabled={mediaBusy}
                    onChange={(event) => {
                      const file = event.target.files[0];
                      event.target.value = '';
                      if (file) image(type, file);
                    }}
                  />
                </label>
                <small id={type + '-details'}>PNG o JPEG · hasta {limit} MiB</small>
                <small id={type + '-error'} className="field-feedback field-error" aria-live="polite">{imageError[type]}</small>
                {user[type + 'Url'] && (
                  <button
                    className="text-button"
                    disabled={mediaBusy}
                    onClick={() => image(type, null, true)}
                  >
                    Quitar {type === 'avatar' ? 'foto' : 'banner'}
                  </button>
                )}
              </div>
            ))}
          </div>
          <p className="hint" role="status">
            {mediaBusy
              ? 'Guardando tu imagen…'
              : 'Se guardan al elegirlas y se comparten dentro de esta red.'}
          </p>
        </section>
        <div className="settings-column">
          <section className="surface settings-block">
            <h2>Acerca de ti</h2>
            <FeedbackForm
              id="profile-form"
              onSubmit={(event) => {
                event.preventDefault();
                save(() => api.saveProfile(description), 'Perfil guardado.');
              }}
            >
              <label>
                Tu alias
                <input value={'@' + user.alias} readOnly />
              </label>
              <label>
                Una breve descripción
                <Field as="textarea" success={`${description.length} / 240`}
                  id="profile-description"
                  value={description}
                  maxLength={240}
                  rows={3}
                  placeholder="Cuéntale algo de ti a la Wired."
                  onChange={(event) => setDescription(event.target.value)}
                />
              </label>
              <SubmitButton className="primary" busy={busy}>
                Guardar perfil
              </SubmitButton>
            </FeedbackForm>
          </section>
          <section className="surface settings-block">
            <h2>La apariencia de tu terminal</h2>
            <FeedbackForm
              id="preferences-form"
              onSubmit={(event) => {
                event.preventDefault();
                save(() => api.savePreferences(preferences), 'Preferencias guardadas.');
              }}
            >
              <label>
                Color de acento
                <select
                  id="pref-accent"
                  value={preferences.acento}
                  onChange={(event) =>
                    setPreferences({ ...preferences, acento: event.target.value })
                  }
                >
                  <option value="azul">Azul Copland</option>
                  <option value="cian">Cian</option>
                  <option value="ambar">Ámbar</option>
                </select>
              </label>
              <label className="checkbox-row">
                <input
                  id="pref-motion"
                  type="checkbox"
                  checked={preferences.animaciones !== false}
                  onChange={(event) =>
                    setPreferences({ ...preferences, animaciones: event.target.checked })
                  }
                />
                <span>
                  Animaciones futuristas de los 2000
                  <small>Barridos de luz, órbitas y paneles con movimiento fluido. Se respeta el movimiento reducido del dispositivo.</small>
                </span>
              </label>
              <label className="checkbox-row">
                <input
                  id="pref-sound"
                  type="checkbox"
                  checked={preferences.sonido}
                  onChange={(event) =>
                    setPreferences({ ...preferences, sonido: event.target.checked })
                  }
                />
                <span>Sonido al navegar</span>
              </label>
              <label>
                Efecto de pantalla CRT · {preferences.crt}%
                <input
                  id="pref-crt"
                  type="range"
                  min="0"
                  max="30"
                  value={preferences.crt}
                  onChange={(event) =>
                    setPreferences({ ...preferences, crt: Number(event.target.value) })
                  }
                />
              </label>
              <button className="primary" disabled={busy}>
                Guardar preferencias
              </button>
              <small className="field-feedback" role="status">
                {preferencesChanged && 'Cambios pendientes de guardar.'}
              </small>
            </FeedbackForm>
          </section>
        </div>
      </div>
      <div className="account-section surface">
        <div>
          <strong>Tu sesión</strong>
          <p className="muted">Conectado como @{user.alias}. Tus datos se conservan al salir.</p>
        </div>
        <button
          className="secondary"
          disabled={busy}
          onClick={async () => {
            setBusy(true);
            try {
              await logout();
            } catch (e) {
              if (alive.current) {
                setError(e.message);
                setBusy(false);
              }
            }
          }}
        >
          <Icon name="logout" size={18} />
          Cerrar sesión
        </button>
      </div>
    </section>
  );
}
