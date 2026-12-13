export const ALLOWED_ATTACHMENT_EXTENSIONS = ['.json', '.sql', '.csv', '.txt', '.md'];

export const MAX_ATTACHMENT_SIZE_MB = Number(import.meta.env.VITE_BEETEL_MAX_ATTACHMENT_MB) || 5;
export const MAX_ATTACHMENT_SIZE_BYTES = MAX_ATTACHMENT_SIZE_MB * 1024 * 1024;
export const MAX_ATTACHMENTS_PER_MESSAGE = Number(import.meta.env.VITE_BEETEL_MAX_ATTACHMENTS) || 5;

export function getFileExtension(fileName = '') {
  const idx = fileName.lastIndexOf('.');
  return idx >= 0 ? fileName.slice(idx).toLowerCase() : '';
}

export function validateAttachment(file, currentCount = 0) {
  if (currentCount >= MAX_ATTACHMENTS_PER_MESSAGE) {
    return `You can attach up to ${MAX_ATTACHMENTS_PER_MESSAGE} files per message.`;
  }
  const ext = getFileExtension(file.name);
  if (!ALLOWED_ATTACHMENT_EXTENSIONS.includes(ext)) {
    return `Unsupported file type "${ext || file.name}". Allowed: ${ALLOWED_ATTACHMENT_EXTENSIONS.join(', ')}`;
  }
  if (file.size > MAX_ATTACHMENT_SIZE_BYTES) {
    return `"${file.name}" exceeds the ${MAX_ATTACHMENT_SIZE_MB} MB file size limit.`;
  }
  return null;
}

export function formatAttachmentsForPrompt(attachments = []) {
  if (!attachments.length) return '';
  return attachments
    .map((att) => `Attached file: ${att.name}\n\`\`\`\n${att.content}\n\`\`\``)
    .join('\n\n');
}

export function parseUserMessageAttachments(content = '') {
  const attachedFiles = [];
  const stripped = String(content).replace(
    /(?:^|\n\n)Attached file:\s*([^\n]+)\n```[\s\S]*?```/g,
    (_, fileName) => {
      attachedFiles.push(fileName.trim());
      return '';
    }
  );
  return { text: stripped.trim(), attachedFiles };
}
