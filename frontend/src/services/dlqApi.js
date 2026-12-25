import { apiClient } from './apiClient';

const unwrap = (res) => (res && typeof res === 'object' && 'data' in res ? res.data : res);

export const getDlqEvents = async (pipelineId) =>
  unwrap(await apiClient.get(`/pipelines/${encodeURIComponent(pipelineId)}/dlq`));

export const reprocessDlqEvents = async (pipelineId, eventIds) =>
  unwrap(await apiClient.post(`/pipelines/${encodeURIComponent(pipelineId)}/dlq/reprocess`, { eventIds }));

export const clearDlqEvents = async (pipelineId) =>
  unwrap(await apiClient.delete(`/pipelines/${encodeURIComponent(pipelineId)}/dlq`));

export const discardDlqEvent = async (pipelineId, eventId) =>
  unwrap(await apiClient.post(`/pipelines/${encodeURIComponent(pipelineId)}/dlq/${encodeURIComponent(eventId)}/discard`));

export default {
  getDlqEvents,
  reprocessDlqEvents,
  clearDlqEvents,
  discardDlqEvent,
};
