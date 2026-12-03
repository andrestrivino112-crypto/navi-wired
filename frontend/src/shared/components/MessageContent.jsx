import { useState } from 'react';

function inline(text) {
  const result = [];
  let cursor = 0;
  for (const match of text.matchAll(/(`[^`\n]+`|\*\*[^*\n]+\*\*)/g)) {
    result.push(text.slice(cursor, match.index));
    const code = match[0].startsWith('`');
    result.push(
      code ? (
        <code key={match.index}>{match[0].slice(1, -1)}</code>
      ) : (
        <strong key={match.index}>{match[0].slice(2, -2)}</strong>
      ),
    );
    cursor = match.index + match[0].length;
  }
  result.push(text.slice(cursor));
  return result;
}
function CodeBlock({ language, text }) {
  const [copied, setCopied] = useState(false),
    [error, setError] = useState(false);
  const copy = async () => {
    try {
      await navigator.clipboard.writeText(text);
      setCopied(true);
      setError(false);
    } catch {
      setError(true);
    }
  };
  return (
    <div className="message-code">
      <div className="code-toolbar">
        <span>{language.slice(0, 30) || 'Código'}</span>
        <button className="text-button" aria-label="Copiar código" onClick={copy}>
          {error ? 'Selecciona para copiar' : copied ? 'Copiado' : 'Copiar'}
        </button>
      </div>
      <pre tabIndex={0} aria-label="Bloque de código">
        <code>{text}</code>
      </pre>
    </div>
  );
}
export default function MessageContent({ text, role = 'assistant' }) {
  if (role !== 'assistant') return <div className="message-text plain-text">{text}</div>;
  const lines = text.split(/\r?\n/),
    blocks = [];
  let paragraph = [],
    list = null;
  const flush = () => {
    if (paragraph.length) blocks.push(<p key={blocks.length}>{inline(paragraph.join('\n'))}</p>);
    paragraph = [];
    list = null;
  };
  for (let index = 0; index < lines.length; index++) {
    const line = lines[index],
      fence = line.match(/^\s*```([^`]*)$/);
    if (fence) {
      flush();
      const code = [];
      while (++index < lines.length && !/^\s*```\s*$/.test(lines[index])) code.push(lines[index]);
      blocks.push(
        <CodeBlock key={blocks.length} language={fence[1].trim()} text={code.join('\n')} />,
      );
      continue;
    }
    const heading = line.match(/^#{1,4}\s+(.+)$/);
    if (heading) {
      flush();
      blocks.push(<h3 key={blocks.length}>{inline(heading[1])}</h3>);
      continue;
    }
    const item = line.match(/^\s*(?:([-*+])|\d+[.)])\s+(.+)$/);
    if (item) {
      const type = item[1] ? 'ul' : 'ol';
      if (!list || list.type !== type) {
        flush();
        list = { type, items: [], key: blocks.length };
        blocks.push(list);
      }
      list.items.push(item[2]);
      continue;
    }
    if (!line.trim()) {
      flush();
      continue;
    }
    if (list) flush();
    paragraph.push(line);
  }
  flush();
  return (
    <div className="message-text">
      {blocks.map((block) =>
        block.items ? (
          block.type === 'ul' ? (
            <ul key={block.key}>
              {block.items.map((item, i) => (
                <li key={i}>{inline(item)}</li>
              ))}
            </ul>
          ) : (
            <ol key={block.key}>
              {block.items.map((item, i) => (
                <li key={i}>{inline(item)}</li>
              ))}
            </ol>
          )
        ) : (
          block
        ),
      )}
    </div>
  );
}
