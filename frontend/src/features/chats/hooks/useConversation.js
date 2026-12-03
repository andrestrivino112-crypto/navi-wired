import { useCallback, useEffect, useRef, useState } from 'react';
import * as api from '../api';

export default function useConversation(friendId, userId, onRead) {
  const [messages, setMessages] = useState([]),
    [loading, setLoading] = useState(true),
    [error, setError] = useState('');
  const [hasOlder, setHasOlder] = useState(false),
    [olderBusy, setOlderBusy] = useState(false);
  const items = useRef([]),
    alive = useRef(false),
    busy = useRef(false),
    callback = useRef(onRead);
  callback.current = onRead;
  const merge = useCallback((incoming) => {
    setMessages((previous) => {
      const map = new Map(previous.map((message) => [message.id, message]));
      for (const message of incoming) map.set(message.id, message);
      const result = [...map.values()].sort((a, b) => a.id - b.id);
      items.current = result;
      return result;
    });
  }, []);
  useEffect(() => {
    alive.current = true;
    const controller = new AbortController();
    let fetching = false,
      first = true;
    const load = async () => {
      if (fetching || document.hidden || controller.signal.aborted) return;
      fetching = true;
      try {
        const result = await api.listMessages(friendId, null, controller.signal);
        if (controller.signal.aborted) return;
        merge(result.mensajes);
        if (first) {
          setHasOlder(result.puedeHaberAnteriores);
          first = false;
        }
        setError('');
        setLoading(false);
        if (result.mensajes.some((message) => message.emisorId !== userId && !message.leidoEn)) {
          await api.markRead(friendId, result.mensajes.at(-1).id, controller.signal);
          if (!controller.signal.aborted) callback.current();
        }
      } catch (e) {
        if (!controller.signal.aborted) {
          setError(e.message);
          setLoading(false);
        }
      } finally {
        fetching = false;
      }
    };
    load();
    const timer = setInterval(load, 3000);
    document.addEventListener('visibilitychange', load);
    return () => {
      alive.current = false;
      controller.abort();
      clearInterval(timer);
      document.removeEventListener('visibilitychange', load);
    };
  }, [friendId, userId, merge]);
  const older = async () => {
    if (busy.current || !items.current.length) return;
    busy.current = true;
    setOlderBusy(true);
    try {
      const result = await api.listMessages(friendId, items.current[0].id);
      if (alive.current) {
        merge(result.mensajes);
        setHasOlder(result.puedeHaberAnteriores);
        setError('');
      }
    } catch (e) {
      if (alive.current) setError(e.message);
    } finally {
      busy.current = false;
      if (alive.current) setOlderBusy(false);
    }
  };
  return { messages, loading, error, hasOlder, olderBusy, older, merge };
}
