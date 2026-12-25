import { apiClient } from './apiClient';

const unwrap = (res) => (res && typeof res === 'object' && 'data' in res ? res.data : res);

export const getDeploymentGroups = async () => unwrap(await apiClient.get('/deployment-groups'));

export const createDeploymentGroup = async (payload) =>
  unwrap(await apiClient.post('/deployment-groups', payload));

export const updateDeploymentGroup = async (id, payload) =>
  unwrap(await apiClient.put(`/deployment-groups/${encodeURIComponent(id)}`, payload));

export const updateDeploymentGroupSettings = async (id, payload) =>
  unwrap(await apiClient.put(`/deployment-groups/${encodeURIComponent(id)}/settings`, payload));

export const deleteDeploymentGroup = async (id) =>
  unwrap(await apiClient.delete(`/deployment-groups/${encodeURIComponent(id)}`));

export const getWorkerNodes = async () => unwrap(await apiClient.get('/worker-nodes'));

export const registerWorkerNode = async (payload) =>
  unwrap(await apiClient.post('/worker-nodes', payload));

export const deleteWorkerNode = async (id) =>
  unwrap(await apiClient.delete(`/worker-nodes/${encodeURIComponent(id)}`));

export default {
  getDeploymentGroups,
  createDeploymentGroup,
  updateDeploymentGroup,
  updateDeploymentGroupSettings,
  deleteDeploymentGroup,
  getWorkerNodes,
  registerWorkerNode,
  deleteWorkerNode,
};
