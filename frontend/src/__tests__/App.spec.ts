import { mount, flushPromises } from '@vue/test-utils';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import App from '../App.vue';
import * as client from '../api/client';

describe('App.vue', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
  });

  it('shows error toast when loading sessions fails', async () => {
    vi.spyOn(client, 'listSessions').mockRejectedValue(new Error('Network error'));

    const wrapper = mount(App);
    await flushPromises();

    expect(wrapper.find('[role="alert"]').text()).toContain('Network error');
    expect(wrapper.text()).toContain('Retry');
  });

  it('renders Confirm and Cancel buttons when pending-action arrives and sends yes', async () => {
    vi.spyOn(client, 'listSessions').mockResolvedValue([]);
    vi.spyOn(client, 'createSession').mockResolvedValue('sess-1');
    const streamSpy = vi.spyOn(client, 'streamCompletion').mockImplementation(
      async (_id, input, handlers) => {
        if (input === 'order item 1') {
          handlers.onAgent('Sales');
          handlers.onToken('Order prepared.');
          handlers.onPendingAction({ token: 'tok-123', summary: 'Order 1x Item #1 ($10.00)' });
          handlers.onDone({
            sessionId: 'sess-1',
            agent: 'Sales',
            text: 'Order prepared.',
            timestamp: new Date().toISOString()
          });
        } else {
          handlers.onAgent('Sales');
          handlers.onToken('Order placed.');
          handlers.onDone({
            sessionId: 'sess-1',
            agent: 'Sales',
            text: 'Order placed.',
            timestamp: new Date().toISOString()
          });
        }
      }
    );

    const wrapper = mount(App);
    await flushPromises();

    const textarea = wrapper.find('#chat-input');
    await textarea.setValue('order item 1');
    await wrapper.find('form.composer').trigger('submit');
    await flushPromises();

    expect(wrapper.find('.pending-banner').exists()).toBe(true);
    expect(wrapper.find('.pending-banner').text()).toContain('Order 1x Item #1');

    const confirmBtn = wrapper.findAll('.pending-banner button').find((b) => b.text() === 'Confirm');
    expect(confirmBtn).toBeDefined();
    await confirmBtn!.trigger('click');
    await flushPromises();

    expect(streamSpy).toHaveBeenCalledWith('sess-1', 'yes', expect.any(Object), expect.any(AbortSignal));
  });
});
