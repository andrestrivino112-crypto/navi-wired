import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './app/App';
import { SessionProvider } from './app/providers/SessionProvider';
import './styles/tokens.css';
import './styles/global.css';
import './styles/layout.css';
import './styles/auth.css';
import './styles/content.css';
import './styles/copland.css';
import './styles/queries.css';
import './styles/wired-motion.css';

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <SessionProvider>
      <App />
    </SessionProvider>
  </StrictMode>,
);
