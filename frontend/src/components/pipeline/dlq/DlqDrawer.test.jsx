import React from 'react';
import { act } from 'react-dom/test-utils';
import { createRoot } from 'react-dom/client';
import { MemoryRouter } from 'react-router-dom';
import DlqDrawer from './DlqDrawer';
import * as dlqApi from '../../../services/dlqApi';

jest.mock('../../../services/dlqApi');

describe('DlqDrawer', () => {
  let container;
  let root;

  beforeEach(() => {
    container = document.createElement('div');
    document.body.appendChild(container);
    root = createRoot(container);
  });

  afterEach(() => {
    act(() => {
      root.unmount();
    });
    container.remove();
    jest.clearAllMocks();
  });

  test('displays global tab counts from totalElements regardless of active tab', async () => {
    dlqApi.getDlqCounts.mockResolvedValue({
      ALL: 998,
      PENDING: 20,
      SUCCEEDED: 978,
      FAILED: 0,
    });
    dlqApi.getDlqEvents.mockResolvedValue({
      content: [{ id: 'ev-1', status: 'PENDING', errorMessage: 'err', errorType: 'PK_DUPLICATE' }],
      totalElements: 20,
      totalPages: 1,
    });

    await act(async () => {
      root.render(
        <MemoryRouter initialEntries={['/pipelines/p1/errors/dlq?dlqStatus=PENDING']}>
          <DlqDrawer open onClose={() => {}} pipelineId="p1" />
        </MemoryRouter>
      );
    });

    expect(container.textContent).toContain('All (998)');
    expect(container.textContent).toContain('Yet to Replay (20)');
    expect(container.textContent).toContain('Succeeded (978)');
    expect(container.textContent).toContain('Failed (0)');
  });
});
