import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import { get, post, setCsrf } from '../../shared/api/client';

const Context = createContext(null);
export function SessionProvider({ children }) {
  const [user, setUser] = useState(null),
    [ready, setReady] = useState(false),
    [error, setError] = useState('');
  const generation = useRef(0);
  const sessionRequest = useRef(null);
  const refresh = useCallback(async () => {
    const turn = ++generation.current;
    setError('');
    // React StrictMode puede montar el efecto dos veces. Compartir el GET
    // evita crear dos sesiones anónimas y mezclar su cookie con otro CSRF.
    const task = sessionRequest.current || (sessionRequest.current = get('/auth/sesion'));
    try {
      const session = await task;
      if (turn !== generation.current) return;
      setCsrf(session.csrf);
      setUser(session.usuario);
      setReady(true);
    } catch (e) {
      if (turn === generation.current) {
        setError(e.message);
        setReady(false);
      }
    } finally {
      if (sessionRequest.current === task) sessionRequest.current = null;
    }
  }, []);
  useEffect(() => {
    refresh();
    const expire = () => {
      generation.current++;
      setUser(null);
      setReady(false);
      setCsrf('');
      refresh();
    };
    window.addEventListener('session-expired', expire);
    return () => {
      generation.current++;
      window.removeEventListener('session-expired', expire);
    };
  }, [refresh]);
  const authenticate = async (mode, data) => {
    const turn = ++generation.current;
    try {
      const session = await post('/auth/' + mode, data);
      if (turn !== generation.current) return;
      setCsrf(session.csrf);
      setUser(session.usuario);
      window.location.hash = '/chats';
    } catch (e) {
      if (e.status === 403) await refresh();
      throw e;
    }
  };
  const logout = async () => {
    await post('/auth/logout');
    generation.current++;
    setUser(null);
    setCsrf('');
    setReady(false);
    window.location.hash = '/login';
    await refresh();
  };
  return (
    <Context value={{ user, updateUser: setUser, ready, error, refresh, authenticate, logout }}>
      {children}
    </Context>
  );
}
export const useSession = () => useContext(Context);
