import { createContext, useCallback, useContext, useEffect, useRef, useState } from 'react';
import * as api from './api';
const Context = createContext(null);
export function FriendsProvider({ children }) {
  const [friends, setFriends] = useState([]),
    [loading, setLoading] = useState(true),
    [error, setError] = useState('');
  const [pending, setPending] = useState(new Set());
  const alive = useRef(false),
    sequence = useRef(0),
    inFlight = useRef(new Set());
  const refresh = useCallback(async () => {
    const turn = ++sequence.current;
    try {
      const items = await api.listFriends();
      if (alive.current && turn === sequence.current) {
        setFriends(items);
        setError('');
      }
    } catch (e) {
      if (alive.current && turn === sequence.current) setError(e.message);
    } finally {
      if (alive.current && turn === sequence.current) setLoading(false);
    }
  }, []);
  useEffect(() => {
    alive.current = true;
    refresh();
    const timer = setInterval(() => {
      if (!document.hidden) refresh();
    }, 4000);
    const onVisible = () => {
      if (!document.hidden) refresh();
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      alive.current = false;
      sequence.current++;
      clearInterval(timer);
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [refresh]);
  const act = async (alias, operation) => {
    if (inFlight.current.has(alias)) return;
    inFlight.current.add(alias);
    setPending(new Set(inFlight.current));
    try {
      await operation();
      await refresh();
    } finally {
      inFlight.current.delete(alias);
      if (alive.current) setPending(new Set(inFlight.current));
    }
  };
  const request = (person) =>
    act(person.alias, async () => {
      const friendship = await api.sendRequest(person.alias);
      if (alive.current) {
        sequence.current++;
        setFriends((items) => [friendship, ...items.filter((f) => f.id !== friendship.id)]);
      }
    });
  const answer = (friend, state) =>
    act(friend.alias, async () => {
      const items = await api.answerRequest(friend.id, state);
      if (alive.current) {
        sequence.current++;
        setFriends(items);
      }
    });
  const remove = (friend) => act(friend.alias, () => api.removeFriend(friend.id));
  return (
    <Context value={{ friends, loading, error, pending, refresh, request, answer, remove }}>
      {children}
    </Context>
  );
}
export const useFriends = () => useContext(Context);
