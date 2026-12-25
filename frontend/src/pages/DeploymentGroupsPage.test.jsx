import React, { act } from 'react';
import { createRoot } from 'react-dom/client';
import { MemoryRouter } from 'react-router-dom';
import DeploymentGroupsPage from './DeploymentGroupsPage';
import * as deploymentGroupApi from '../services/deploymentGroupApi';

global.IS_REACT_ACT_ENVIRONMENT = true;

jest.mock('../services/deploymentGroupApi');
jest.mock('../contexts/NotificationContext', () => ({
  useNotification: () => ({
    success: jest.fn(),
    error: jest.fn(),
  }),
}));

const MOCK_NODES = [
  {
    id: 'node-1',
    name: 'worker-us-1',
    host: '10.0.1.10',
    port: 8081,
    status: 'ONLINE',
    cpuUsagePercent: 24,
    freeMemoryMb: 2048,
    activePipelines: 3,
  },
  {
    id: 'node-2',
    name: 'worker-eu-1',
    host: '10.0.2.15',
    port: 8081,
    status: 'DEGRADED',
    cpuUsagePercent: 78,
    freeMemoryMb: 512,
    activePipelines: 1,
  },
];

const MOCK_GROUPS = [
  {
    id: 'grp-default',
    name: 'Default',
    description: 'System default group',
    communicationMode: 'PULL',
    isDefault: true,
    nodeIds: ['node-1'],
  },
  {
    id: 'grp-custom',
    name: 'Analytics',
    description: 'Analytics workers',
    communicationMode: 'PUSH',
    isDefault: false,
    nodeIds: ['node-1', 'node-2'],
  },
];

const setInputValue = (input, value) => {
  const setter = Object.getOwnPropertyDescriptor(window.HTMLInputElement.prototype, 'value').set;
  setter.call(input, value);
  input.dispatchEvent(new Event('input', { bubbles: true }));
};

describe('DeploymentGroupsPage', () => {
  let container = null;
  let root = null;

  beforeEach(() => {
    jest.clearAllMocks();
    deploymentGroupApi.getDeploymentGroups.mockResolvedValue(MOCK_GROUPS);
    deploymentGroupApi.getWorkerNodes.mockResolvedValue(MOCK_NODES);
    deploymentGroupApi.createDeploymentGroup.mockResolvedValue({
      id: 'grp-abc',
      name: 'ABC',
      communicationMode: 'PULL',
      nodeIds: ['node-1'],
    });
    deploymentGroupApi.registerWorkerNode.mockResolvedValue({
      id: 'node-3',
      name: 'worker-ap-1',
      host: '10.0.3.20',
      port: 8081,
      status: 'ONLINE',
    });
    deploymentGroupApi.deleteDeploymentGroup.mockResolvedValue(null);
    deploymentGroupApi.updateDeploymentGroupSettings.mockResolvedValue({});

    container = document.createElement('div');
    document.body.appendChild(container);
    root = createRoot(container);
  });

  afterEach(() => {
    act(() => root.unmount());
    container.remove();
    container = null;
  });

  const renderPage = async () => {
    await act(async () => {
      root.render(
        <MemoryRouter>
          <DeploymentGroupsPage />
        </MemoryRouter>
      );
    });
  };

  test('renders deployment groups and worker nodes', async () => {
    await renderPage();

    const defaultCard = container.querySelector('[data-testid="deployment-group-card-Default"]');
    const analyticsCard = container.querySelector('[data-testid="deployment-group-card-Analytics"]');
    expect(defaultCard).not.toBeNull();
    expect(defaultCard.textContent).toContain('Default');
    expect(defaultCard.textContent).toContain('PULL');
    expect(analyticsCard).not.toBeNull();
    expect(analyticsCard.textContent).toContain('PUSH');

    const usRow = container.querySelector('[data-testid="worker-node-row-worker-us-1"]');
    const euRow = container.querySelector('[data-testid="worker-node-row-worker-eu-1"]');
    expect(usRow).not.toBeNull();
    expect(usRow.textContent).toContain('10.0.1.10:8081');
    expect(usRow.textContent).toContain('ONLINE');
    expect(usRow.textContent).toContain('24%');
    expect(usRow.textContent).toContain('2048 MB');
    expect(euRow).not.toBeNull();
    expect(euRow.textContent).toContain('DEGRADED');
  });

  test('creates a deployment group with selected nodes', async () => {
    await renderPage();

    const newGroupBtn = Array.from(container.querySelectorAll('button')).find((b) =>
      b.textContent.includes('New Deployment Group')
    );
    await act(async () => {
      newGroupBtn.click();
    });

    const modal = container.querySelector('[data-testid="deployment-group-modal"]');
    expect(modal).not.toBeNull();

    await act(async () => {
      setInputValue(modal.querySelector('#group-name-input'), 'ABC');
      setInputValue(modal.querySelector('#group-description-input'), 'Custom ABC group');
      const checkbox = modal.querySelector('input[type="checkbox"]');
      checkbox.click();
    });

    const submitBtn = Array.from(modal.querySelectorAll('button')).find((b) =>
      b.textContent.includes('Create Group')
    );
    await act(async () => {
      submitBtn.click();
    });

    expect(deploymentGroupApi.createDeploymentGroup).toHaveBeenCalledWith({
      name: 'ABC',
      description: 'Custom ABC group',
      communicationMode: 'PULL',
      nodeIds: ['node-1'],
    });
  });

  test('connects a new worker node by IP', async () => {
    await renderPage();

    const connectBtn = Array.from(container.querySelectorAll('button')).find((b) =>
      b.textContent.includes('Connect Node')
    );
    await act(async () => {
      connectBtn.click();
    });

    const modal = container.querySelector('[data-testid="connect-node-modal"]');
    expect(modal).not.toBeNull();

    await act(async () => {
      setInputValue(modal.querySelector('#node-name-input'), 'worker-ap-1');
      setInputValue(modal.querySelector('#node-host-input'), '10.0.3.20');
      setInputValue(modal.querySelector('#node-port-input'), '8081');
      setInputValue(modal.querySelector('#node-token-input'), 'secret-token');
    });

    const submitBtn = modal.querySelector('button[type="submit"]');
    await act(async () => {
      submitBtn.click();
    });

    expect(deploymentGroupApi.registerWorkerNode).toHaveBeenCalledWith({
      name: 'worker-ap-1',
      host: '10.0.3.20',
      port: 8081,
      authToken: 'secret-token',
    });
  });

  test('protects Default group from deletion while allowing custom group deletion', async () => {
    await renderPage();

    expect(container.querySelector('button[aria-label="Delete Default"]')).toBeNull();
    const settingsCustomBtn = container.querySelector('button[aria-label="Settings Analytics"]');
    expect(settingsCustomBtn).not.toBeNull();

    await act(async () => {
      settingsCustomBtn.click();
    });

    const deleteCustomBtn = container.querySelector('button[aria-label="Delete Analytics"]');
    expect(deleteCustomBtn).not.toBeNull();

    await act(async () => {
      deleteCustomBtn.click();
    });

    const confirmDeleteBtn = Array.from(container.querySelectorAll('button')).find(
      (b) => b.textContent.trim() === 'Delete'
    );
    expect(confirmDeleteBtn).not.toBeUndefined();

    await act(async () => {
      confirmDeleteBtn.click();
    });

    expect(deploymentGroupApi.deleteDeploymentGroup).toHaveBeenCalledWith('grp-custom');
  });

  test('opens settings drawer, updates strategy and threshold, and saves settings', async () => {
    await renderPage();

    const settingsBtn = container.querySelector('button[aria-label="Settings Default"]');
    expect(settingsBtn).not.toBeNull();

    await act(async () => {
      settingsBtn.click();
    });

    const drawer = container.querySelector('[data-testid="deployment-group-settings-drawer"]');
    expect(drawer).not.toBeNull();

    const strategySelect = drawer.querySelector('#node-selection-strategy');
    await act(async () => {
      const setter = Object.getOwnPropertyDescriptor(
        window.HTMLSelectElement.prototype,
        'value'
      ).set;
      setter.call(strategySelect, 'LEAST_CPU');
      strategySelect.dispatchEvent(new Event('change', { bubbles: true }));
    });

    const cpuToggle = drawer.querySelector('button[aria-label="Toggle Max CPU Usage threshold"]');
    await act(async () => {
      cpuToggle.click();
    });

    const cpuSlider = drawer.querySelector('#max-cpu-slider');
    expect(cpuSlider).not.toBeNull();
    await act(async () => {
      setInputValue(cpuSlider, '75');
    });

    const saveBtn = Array.from(drawer.querySelectorAll('button')).find((b) =>
      b.textContent.includes('Save Settings')
    );
    await act(async () => {
      saveBtn.click();
    });

    expect(deploymentGroupApi.updateDeploymentGroupSettings).toHaveBeenCalledWith('grp-default', {
      selectionStrategy: 'LEAST_CPU',
      maxCpuPercent: 75,
      minFreeMemoryPercent: null,
    });
  });
});
