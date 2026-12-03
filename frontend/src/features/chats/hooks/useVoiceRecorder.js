import { useCallback, useEffect, useRef, useState } from 'react';

export default function useVoiceRecorder(onReady, onError) {
  const [recording, setRecording] = useState(false),
    [requesting, setRequesting] = useState(false),
    [seconds, setSeconds] = useState(0);
  const current = useRef(null),
    stream = useRef(null),
    timer = useRef(null),
    token = useRef(0);
  const callbacks = useRef({ onReady, onError });
  callbacks.current = { onReady, onError };
  const release = useCallback(() => {
    clearInterval(timer.current);
    timer.current = null;
    stream.current?.getTracks().forEach((track) => track.stop());
    stream.current = null;
  }, []);
  const cancel = useCallback(() => {
    token.current++;
    const recorder = current.current;
    current.current = null;
    if (recorder?.state !== 'inactive' && recorder) recorder.stop();
    release();
    setRecording(false);
    setRequesting(false);
    setSeconds(0);
  }, [release]);
  useEffect(
    () => () => {
      token.current++;
      if (current.current && current.current.state !== 'inactive') current.current.stop();
      current.current = null;
      release();
    },
    [release],
  );
  const start = async () => {
    if (current.current || requesting) return;
    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      callbacks.current.onError(
        'Para grabar necesitas HTTPS o localhost y permiso de micrófono. También puedes elegir «Subir audio».',
      );
      return;
    }
    const turn = ++token.current;
    setRequesting(true);
    try {
      const audio = await navigator.mediaDevices.getUserMedia({ audio: true });
      if (turn !== token.current) {
        audio.getTracks().forEach((track) => track.stop());
        return;
      }
      stream.current = audio;
      const mime = ['audio/webm;codecs=opus', 'audio/mp4', 'audio/ogg;codecs=opus'].find((type) =>
        MediaRecorder.isTypeSupported(type),
      );
      const recorder = new MediaRecorder(audio, mime ? { mimeType: mime } : undefined),
        chunks = [];
      current.current = recorder;
      recorder.addEventListener('dataavailable', (event) => {
        if (event.data.size) chunks.push(event.data);
      });
      recorder.addEventListener('error', () => {
        if (turn !== token.current) return;
        cancel();
        callbacks.current.onError('La grabación se interrumpió. Puedes intentarlo otra vez.');
      });
      recorder.addEventListener('stop', () => {
        if (turn !== token.current) return;
        current.current = null;
        release();
        setRecording(false);
        setRequesting(false);
        callbacks.current.onReady(
          new Blob(chunks, { type: recorder.mimeType || mime || 'audio/webm' }),
        );
      });
      recorder.start(250);
      setRequesting(false);
      setRecording(true);
      setSeconds(0);
      const started = Date.now();
      timer.current = setInterval(() => {
        const elapsed = Math.floor((Date.now() - started) / 1000);
        setSeconds(elapsed);
        if (elapsed >= 60 && recorder.state === 'recording') recorder.stop();
      }, 250);
    } catch (error) {
      if (turn !== token.current) return;
      cancel();
      callbacks.current.onError(
        error.name === 'NotAllowedError'
          ? 'El micrófono no está permitido. Actívalo en tu navegador o usa «Subir audio».'
          : 'No pudimos abrir el micrófono. Comprueba que esté conectado o usa «Subir audio».',
      );
    }
  };
  const stop = () => {
    if (current.current?.state === 'recording') current.current.stop();
  };
  return { recording, requesting, seconds, start, stop, cancel };
}
