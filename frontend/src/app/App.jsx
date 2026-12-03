import { useEffect, useState } from 'react';
import { useSession } from './providers/SessionProvider';
import { FriendsProvider, useFriends } from '../features/friends/FriendsProvider';
import AuthPage from '../features/auth/AuthPage';
import LogoutButton from '../features/auth/LogoutButton';
import FriendsPage from '../features/friends/FriendsPage';
import ChatsPage from '../features/chats/ChatsPage';
import ContactsPage from '../features/contacts/ContactsPage';
import FeedPage from '../features/feed/FeedPage';
import EchoPage from '../features/echo/EchoPage';
import SettingsPage from '../features/settings/SettingsPage';
import BenchmarkPage from '../features/benchmark/BenchmarkPage';
import Icon from '../shared/components/Icon';
import Avatar from '../shared/components/Avatar';
import WindowTitle from '../shared/components/WindowTitle';
import WiredBackdrop from '../shared/components/WiredBackdrop';
import { get } from '../shared/api/client';

const sections = [
  { id: 'chats', label: 'Chats', icon: 'chats' },
  { id: 'amigos', label: 'Amigos', icon: 'friends' },
  { id: 'muro', label: 'Muro', icon: 'feed' },
  { id: 'echo', label: 'Echo', icon: 'echo' },
  { id: 'contactos', label: 'Contactos', icon: 'contacts' },
  { id: 'ajustes', label: 'Ajustes', icon: 'settings' },
];
const navigate = (path) => {
  location.hash = '/' + path;
};
function route() {
  const [section, id] = location.hash.replace(/^#\/?/, '').split('/');
  return {
    section: section === 'benchmark' || sections.some((s) => s.id === section) ? section : 'chats',
    selectedId: /^[1-9][0-9]*$/.test(id || '') ? Number(id) : null,
  };
}
function Workspace() {
  const { user } = useSession(),
    network = useFriends();
  const [current, setCurrent] = useState(route),
    [online, setOnline] = useState(true);
  const preferences = user.preferencias;
  useEffect(() => {
    const change = () => setCurrent(route());
    window.addEventListener('hashchange', change);
    return () => window.removeEventListener('hashchange', change);
  }, []);
  useEffect(() => {
    document.body.dataset.accent = preferences.acento === 'violeta' ? 'azul' : preferences.acento;
    document.body.dataset.motion = String(preferences.animaciones !== false);
    document.documentElement.style.setProperty('--crt', preferences.crt / 100);
    return () => document.documentElement.style.setProperty('--crt', '0');
  }, [preferences]);
  useEffect(() => {
    let alive = true;
    const check = async () => {
      try {
        const state = await get('/estado');
        if (alive) setOnline(state.conectado);
      } catch {
        if (alive) setOnline(false);
      }
    };
    check();
    const timer = setInterval(check, 30000);
    return () => {
      alive = false;
      clearInterval(timer);
    };
  }, []);
  const incoming = network.friends.filter((f) => f.estado === 'pendiente' && !f.enviada).length;
  const unread = network.friends.reduce((sum, friend) => sum + friend.sinLeer, 0);
  const onNavigate = () => {
    if (!preferences.sonido) return;
    try {
      const audio = new AudioContext(),
        tone = audio.createOscillator(),
        gain = audio.createGain();
      gain.gain.value = 0.02;
      tone.frequency.value = 620;
      tone.connect(gain);
      gain.connect(audio.destination);
      tone.start();
      tone.stop(audio.currentTime + 0.055);
      tone.onended = () => audio.close();
    } catch {
      /* Navegar no depende del permiso de audio. */
    }
  };
  const navKeys = (event) => {
    const links = [...event.currentTarget.querySelectorAll('a')],
      index = links.indexOf(document.activeElement);
    const next =
      event.key === 'Home'
        ? 0
        : event.key === 'End'
          ? links.length - 1
          : event.key === 'ArrowRight'
            ? (index + 1) % links.length
            : event.key === 'ArrowLeft'
              ? (index + links.length - 1) % links.length
              : null;
    if (next !== null) {
      event.preventDefault();
      links[next].focus();
    }
  };
  return (
    <div className="app-shell" id="desktop">
      <a
        className="skip-link"
        href="#main-content"
        onClick={(event) => {
          event.preventDefault();
          document.getElementById('main-content').focus();
        }}
      >
        Saltar al contenido
      </a>
      <div className="crt-overlay" aria-hidden="true" />
      <WiredBackdrop />
      <header className="app-bar">
        <a className="brand" href="#/chats" aria-label="NAVI WIRED, ir a Chats">
          <img src="/assets/icons/copland-eye.svg" width="33" height="33" alt="" />
          <span>
            NAVI <b>WIRED</b>
          </span>
        </a>
        <nav aria-label="Navegación principal" onKeyDown={navKeys}>
          {sections.map((section, index) => {
            const count = section.id === 'chats' ? unread : section.id === 'amigos' ? incoming : 0;
            return (
              <a
                key={section.id}
                id={'nav-' + section.id}
                href={'#/' + section.id}
                aria-current={current.section === section.id ? 'page' : undefined}
                className={current.section === section.id ? 'active' : ''}
                onClick={onNavigate}
              >
                <Icon name={section.icon} size={19} />
                <span className="nav-index" aria-hidden="true">{String(index + 1).padStart(2, '0')}</span>
                <span>{section.label}</span>
                {count > 0 && (
                  <span
                    className="nav-count"
                    aria-label={
                      count + (section.id === 'amigos' ? ' solicitudes' : ' mensajes sin leer')
                    }
                  >
                    {count > 99 ? '99+' : count}
                  </span>
                )}
              </a>
            );
          })}
        </nav>
        <div className="bar-account">
          <span
            className={'connection-pill' + (online ? '' : ' offline')}
            title={online ? 'Conectado a la red' : 'No se pudo conectar al servidor'}
          >
            <i className="status-light" />
            {online ? 'CONECTADO' : 'SIN CONEXIÓN'}
          </span>
          <a className="account-link" href="#/ajustes" aria-label="Abrir mi perfil">
            <Avatar alias={user.alias} src={user.avatarUrl} size="sm" />
            <span>@{user.alias}</span>
          </a>
        </div>
      </header>
      <main id="main-content" tabIndex={-1} className={'app-main view-' + current.section}>
        <div className="view-container" key={current.section} data-section={current.section}>
          <WindowTitle section={current.section}><LogoutButton /></WindowTitle>
          {current.section === 'chats' ? (
            <ChatsPage selectedId={current.selectedId} navigate={navigate} />
          ) : current.section === 'amigos' ? (
            <FriendsPage navigate={navigate} />
          ) : current.section === 'muro' ? (
            <FeedPage />
          ) : current.section === 'echo' ? (
            <EchoPage />
          ) : current.section === 'contactos' ? (
            <ContactsPage />
          ) : current.section === 'benchmark' ? (
            <BenchmarkPage />
          ) : (
            <SettingsPage />
          )}
        </div>
      </main>
    </div>
  );
}
export default function App() {
  const { user } = useSession();
  return user ? (
    <FriendsProvider key={user.id}>
      <Workspace />
    </FriendsProvider>
  ) : (
    <AuthPage />
  );
}
