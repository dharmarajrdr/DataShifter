import React from 'react';
import { createRoot } from 'react-dom/client';
import { act } from 'react-dom/test-utils';
import { MemoryRouter } from 'react-router-dom';
import { usePipelineWizard } from './usePipelineWizard';
import { connectionApi, namespaceApi, pipelineApi } from '../../../services/api';
import { adapterApi } from '../../../services/adapterApi';
import { marketplaceApi } from '../../../services/marketplaceApi';

jest.mock('../../../contexts/NotificationContext', () => ({
  useNotification: () => ({ error: jest.fn(), success: jest.fn() }),
}));

jest.mock('../../../services/api', () => ({
  namespaceApi: { getAll: jest.fn() },
  connectionApi: { getAll: jest.fn() },
  pipelineApi: { getById: jest.fn(), create: jest.fn(), update: jest.fn() },
}));

jest.mock('../../../services/adapterApi', () => ({
  adapterApi: { getAll: jest.fn() },
}));

jest.mock('../../../services/marketplaceApi', () => ({
  marketplaceApi: { getCatalog: jest.fn() },
}));

const HookHarness = ({ onState }) => {
  const state = usePipelineWizard();
  React.useEffect(() => {
    onState(state);
  }, [state, onState]);
  return null;
};

describe('usePipelineWizard draft hydration', () => {
  let container;
  let root;

  beforeEach(() => {
    jest.clearAllMocks();
    container = document.createElement('div');
    document.body.appendChild(container);
    root = createRoot(container);
    connectionApi.getAll.mockResolvedValue({ data: [] });
    adapterApi.getAll.mockResolvedValue({
      data: [
        { id: 'oracle-gg-reader', adapterKey: 'oracle-gg-reader', adapterType: 'READER', name: 'Oracle GG' },
        { id: 'postgres-writer', adapterKey: 'postgres-writer', adapterType: 'WRITER', name: 'Postgres Writer' },
      ],
    });
    marketplaceApi.getCatalog.mockResolvedValue({ data: [] });
  });

  afterEach(() => {
    act(() => {
      root.unmount();
    });
    container.remove();
  });

  test('hydrates namespaceId, source, target, sourceAdapter, targetAdapter from draft and does not overwrite namespaceId with Default', async () => {
    let resolveNamespaces;
    namespaceApi.getAll.mockImplementation(
      () => new Promise((resolve) => { resolveNamespaces = resolve; })
    );

    pipelineApi.getById.mockResolvedValue({
      data: {
        id: 'draft-123',
        name: 'My Draft Pipeline',
        description: 'Draft desc',
        namespaceId: 'ns-custom',
        sourceConnectionId: 'conn-src-1',
        targetConnectionId: 'conn-tgt-2',
        sourceAdapterId: 'oracle-gg-reader',
        targetAdapterId: 'postgres-writer',
        tables: [],
      },
    });

    let latestState;
    await act(async () => {
      root.render(
        <MemoryRouter initialEntries={['/pipelines/new?draftId=draft-123&step=1']}>
          <HookHarness onState={(s) => { latestState = s; }} />
        </MemoryRouter>
      );
    });

    expect(latestState.config.namespaceId).toBe('ns-custom');

    // Resolve namespaceApi.getAll() AFTER draft hydration to ensure Default does not overwrite ns-custom
    await act(async () => {
      resolveNamespaces({
        data: [
          { id: 'ns-default', name: 'Default' },
          { id: 'ns-custom', name: 'Custom' },
        ],
      });
    });

    expect(latestState.config.namespaceId).toBe('ns-custom');
    expect(latestState.config.source).toBe('conn-src-1');
    expect(latestState.config.target).toBe('conn-tgt-2');
    expect(latestState.config.sourceAdapter).toBe('oracle-gg-reader');
    expect(latestState.config.targetAdapter).toBe('postgres-writer');
  });
});
