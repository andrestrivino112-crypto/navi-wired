import Icon from './Icon';

const windows = {
  chats: { title: 'Chats · Conversaciones personales', code: 'MESSAGES.APP', icon: 'chats' },
  amigos: { title: 'Amigos · Tu red en la Wired', code: 'FRIENDS.APP', icon: 'friends' },
  muro: { title: 'Wired Feed · Publicaciones', code: 'WIRED.FEED', icon: 'feed' },
  echo: { title: 'Echo · Canal privado', code: 'ECHO.APP', icon: 'echo' },
  contactos: { title: 'Directorio de contactos', code: 'CONTACTS.APP', icon: 'contacts' },
  ajustes: { title: 'Entorno · Perfil y preferencias', code: 'NAVI.SETUP', icon: 'settings' },
  benchmark: { title: 'Benchmark · Usuarios / REST y Servlet', code: 'BENCHMARK.APP', icon: 'contacts' },
};

// El marco es visual: conserva las rutas y los controles de cada módulo React.
export default function WindowTitle({ section, children }) {
  const window = windows[section] || windows.chats;
  return (
    <div className="window-titlebar">
      <Icon name={window.icon} size={15} />
      <span className="window-caption">{window.title}</span>
      <span className="window-code" aria-hidden="true">{window.code}</span>
      <span className="window-grip" aria-hidden="true" />
      {children}
    </div>
  );
}
