export const TABS = [
  { key: 'ALL', label: 'All' },
  { key: 'PENDING', label: 'Yet to Replay' },
  { key: 'SUCCEEDED', label: 'Succeeded' },
  { key: 'FAILED', label: 'Failed' },
];

export const isSucceededStatus = (status) => {
  const s = (status || '').toUpperCase();
  return s === 'REPROCESSED' || s === 'SUCCEEDED' || s === 'SUCCESS';
};

export const isFailedStatus = (status) => {
  const s = (status || '').toUpperCase();
  return s === 'FAILED' || s === 'REPROCESS_FAILED' || s === 'ERROR';
};

export const formatJsonString = (payloadJson) => {
  try {
    return JSON.stringify(JSON.parse(payloadJson), null, 2);
  } catch {
    return payloadJson;
  }
};

export const renderHighlightedJson = (payloadJson) => {
  const formatted = formatJsonString(payloadJson);
  const tokenRegex = /("(\\u[a-zA-Z0-9]{4}|\\[^u]|[^\\"])*"(\s*:)?|\b(true|false|null)\b|-?\d+(?:\.\d*)?(?:[eE][+-]?\d+)?)/g;
  const parts = [];
  let lastIndex = 0;
  let match;
  let key = 0;

  while ((match = tokenRegex.exec(formatted)) !== null) {
    if (match.index > lastIndex) {
      parts.push(
        <span key={key++} style={{ color: '#64748b' }}>
          {formatted.slice(lastIndex, match.index)}
        </span>
      );
    }
    const token = match[0];
    let color = '#d97706';
    if (token.startsWith('"')) {
      color = token.endsWith(':') ? '#7c3aed' : '#059669';
    } else if (token === 'true' || token === 'false') {
      color = '#2563eb';
    } else if (token === 'null') {
      color = '#dc2626';
    }
    parts.push(
      <span key={key++} style={{ color }}>
        {token}
      </span>
    );
    lastIndex = tokenRegex.lastIndex;
  }

  if (lastIndex < formatted.length) {
    parts.push(
      <span key={key++} style={{ color: '#64748b' }}>
        {formatted.slice(lastIndex)}
      </span>
    );
  }

  return parts;
};
