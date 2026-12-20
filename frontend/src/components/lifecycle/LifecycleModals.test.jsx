import React from 'react';
import { act } from 'react';
import { createRoot } from 'react-dom/client';
import { DeployModal, UndeployConfirmModal } from './index';
import * as deploymentGroupApi from '../../services/deploymentGroupApi';

jest.mock('../../services/deploymentGroupApi');

describe('Lifecycle Modals', () => {
  let container;
  let root;

  beforeEach(() => {
    jest.clearAllMocks();
    container = document.createElement('div');
    document.body.appendChild(container);
    root = createRoot(container);
    deploymentGroupApi.getDeploymentGroups.mockResolvedValue([
      { id: 'grp-default', name: 'Default Group' },
      { id: 'grp-prod', name: 'Production Cluster' },
    ]);
  });

  afterEach(() => {
    act(() => {
      root.unmount();
    });
    container.remove();
  });

  test('DeployModal fetches deployment groups, pre-selects lastDeploymentGroupId, and confirms', async () => {
    const onConfirm = jest.fn();
    await act(async () => {
      root.render(
        <DeployModal
          isOpen={true}
          onClose={jest.fn()}
          onConfirm={onConfirm}
          lastDeploymentGroupId="grp-prod"
          entityName="Orders Pipeline"
        />
      );
    });

    const select = container.querySelector('#deploy-group-select');
    expect(select).not.toBeNull();
    expect(select.value).toBe('grp-prod');

    const confirmBtn = container.querySelector('#deploy-modal-confirm');
    await act(async () => {
      confirmBtn.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    });
    expect(onConfirm).toHaveBeenCalledWith('grp-prod');
  });

  test('UndeployConfirmModal displays checkpoint warning and confirms undeploy', () => {
    const onConfirm = jest.fn();
    const onClose = jest.fn();

    act(() => {
      root.render(
        <UndeployConfirmModal
          isOpen={true}
          onClose={onClose}
          onConfirm={onConfirm}
          entityName="Orders Pipeline"
        />
      );
    });

    expect(container.textContent).toContain(
      'The checkpoints will be cleared. Do you want to clear the checkpoints and undeploy?'
    );

    const confirmBtn = container.querySelector('#undeploy-modal-confirm');
    act(() => {
      confirmBtn.click();
    });
    expect(onConfirm).toHaveBeenCalledTimes(1);
  });
});
