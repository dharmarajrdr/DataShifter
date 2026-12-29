import { apiClient } from './apiClient';

const unwrap = (res) => (res && typeof res === 'object' && 'data' in res ? res.data : res);

export const getDlqEvents = async (pipelineId, { page = 0, size = 20, status } = {}) => {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (status) params.set('status', status);
  return unwrap(await apiClient.get(`/pipelines/${encodeURIComponent(pipelineId)}/dlq?${params.toString()}`));
};

export const reprocessDlqEvents = async (pipelineId, eventIds) =>
  unwrap(await apiClient.post(`/pipelines/${encodeURIComponent(pipelineId)}/dlq/reprocess`, { eventIds }));

export const clearDlqEvents = async (pipelineId) =>
  unwrap(await apiClient.delete(`/pipelines/${encodeURIComponent(pipelineId)}/dlq`));

export const discardDlqEvent = async (pipelineId, eventId) =>
  unwrap(await apiClient.post(`/pipelines/${encodeURIComponent(pipelineId)}/dlq/${encodeURIComponent(eventId)}/discard`));

export const getDlqCounts = async (pipelineId) =>
  unwrap(await apiClient.get(`/pipelines/${encodeURIComponent(pipelineId)}/dlq/counts`));

export default {
  getDlqEvents,
  getDlqCounts,
  reprocessDlqEvents,
  clearDlqEvents,
  discardDlqEvent,
};
