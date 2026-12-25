import React, { act } from 'react';
import { createRoot } from 'react-dom/client';
import DlqEventsPanel from './DlqEventsPanel';
import {
  clearDlqEvents,
  discardDlqEvent,
  getDlqEvents,
  reprocessDlqEvents,
} from '../../../services/dlqApi';

global.IS_REACT_ACT_ENVIRONMENT = true;

jest.mock('../../../services/dlqApi', () => ({
  getDlqEvents: jest.fn(),
  reprocessDlqEvents: jest.fn(),
  clearDlqEvents: jest.fn(),
  discardDlqEvent: jest.fn(),
}));

const mockEvents = [
  {
    id: 'evt-1',
    sourceTable: 'SRC_USERS',
    targetTable: 'TGT_USERS',
    errorMessage: 'Unique constraint violation',
    status: 'FAILED',
    retryCount: 2,
    createdAt: '2026-12-25T08:00:00Z',
    payloadJson: '{"id":101,"email":"a@b.com"}',
  },
];

describe('DlqEventsPanel', () => {
  let container;
  let root;

  beforeEach(() => {
    jest.clearAllMocks();
    getDlqEvents.mockResolvedValue(mockEvents);
    reprocessDlqEvents.mockResolvedValue({});
    discardDlqEvent.mockResolvedValue({});
    clearDlqEvents.mockResolvedValue({});
    container = document.createElement('div');
    document.body.appendChild(container);
    root = createRoot(container);
  });

  afterEach(() => {
    act(() => {
      root.unmount();
    });
    container.remove();
  });

  const renderPanel = async () => {
    await act(async () => {
      root.render(<DlqEventsPanel pipelineId="pipe-1" />);
    });
  };

  const findButton = (label) =>
    Array.from(container.querySelectorAll('button')).find((b) => b.textContent.trim() === label);

  test('renders DLQ events and allows read-only payload inspection', async () => {
    await renderPanel();

    expect(container.textContent).toContain('SRC_USERS');
    expect(container.textContent).toContain('TGT_USERS');
    expect(container.textContent).toContain('Unique constraint violation');
    expect(container.textContent).toContain('FAILED');
    expect(container.textContent).toContain('2');

    await act(async () => {
      findButton('Inspect').click();
    });

    const viewer = container.querySelector('[data-testid="dlq-payload-viewer"]');
    expect(viewer).not.toBeNull();
    expect(viewer.tagName).toBe('PRE');
    expect(viewer.textContent).toContain('"email": "a@b.com"');
  });

  test('triggers Reprocess for an event', async () => {
    await renderPanel();

    await act(async () => {
      findButton('Reprocess').click();
    });

    expect(reprocessDlqEvents).toHaveBeenCalledWith('pipe-1', ['evt-1']);
  });

  test('triggers Discard for an event', async () => {
    await renderPanel();

    await act(async () => {
      findButton('Discard').click();
    });

    expect(discardDlqEvent).toHaveBeenCalledWith('pipe-1', 'evt-1');
  });

  test('triggers Clear DLQ', async () => {
    await renderPanel();

    await act(async () => {
      findButton('Clear DLQ').click();
    });

    expect(clearDlqEvents).toHaveBeenCalledWith('pipe-1');
  });
});
