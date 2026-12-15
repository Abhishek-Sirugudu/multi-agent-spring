<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue';
import SafeMarkdown from './components/SafeMarkdown.vue';
import {
  createSession,
  deleteSession,
  getMessages,
  listSessions,
  streamCompletion,
  type ChatMessageDto,
  type ChatSessionDto,
  type PendingActionEvent
} from './api/client';

interface UiMessage {
  id: string;
  role: string;
  text: string;
  timestamp: string;
}

const sessions = ref<ChatSessionDto[]>([]);
const activeSessionId = ref<string | null>(null);
const messagesBySession = ref<Record<string, UiMessage[]>>({});
const loadingSessions = ref(false);
const loadingMessages = ref(false);
const streaming = ref(false);
const draft = ref('');
const errorMessage = ref<string | null>(null);
const lastFailedInput = ref<string | null>(null);
const pendingAction = ref<PendingActionEvent | null>(null);
const drawerOpen = ref(false);
const deleteTargetId = ref<string | null>(null);
const threadRef = ref<HTMLElement | null>(null);
let abortController: AbortController | null = null;

const activeMessages = computed<UiMessage[]>(() => {
  if (!activeSessionId.value) return [];
  return messagesBySession.value[activeSessionId.value] ?? [];
});

const activeSession = computed(() =>
  sessions.value.find((s) => s.sessionId === activeSessionId.value) ?? null
);

function formatTimestamp(ts?: string): string {
  if (!ts) return '';
  const d = new Date(ts);
  return Number.isNaN(d.getTime()) ? '' : d.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
}

async function scrollToBottom() {
  await nextTick();
  if (threadRef.value) {
    threadRef.value.scrollTop = threadRef.value.scrollHeight;
  }
}

async function loadInitialSessions() {
  loadingSessions.value = true;
  errorMessage.value = null;
  try {
    sessions.value = await listSessions();
    if (sessions.value.length > 0) {
      await selectSession(sessions.value[0].sessionId);
    }
  } catch (err) {
    errorMessage.value = err instanceof Error ? err.message : 'Unable to load conversations.';
  } finally {
    loadingSessions.value = false;
  }
}

async function selectSession(id: string) {
  activeSessionId.value = id;
  drawerOpen.value = false;
  pendingAction.value = null;
  if (!messagesBySession.value[id]) {
    loadingMessages.value = true;
    try {
      const dtoList: ChatMessageDto[] = await getMessages(id);
      messagesBySession.value[id] = dtoList.map((m, idx) => ({
        id: `${id}-${idx}-${m.timestamp ?? ''}`,
        role: m.role,
        text: m.text,
        timestamp: m.timestamp ?? new Date().toISOString()
      }));
    } catch (err) {
      errorMessage.value = err instanceof Error ? err.message : 'Unable to load messages.';
    } finally {
      loadingMessages.value = false;
    }
  }
  await scrollToBottom();
}

function startNewDraftChat() {
  activeSessionId.value = null;
  pendingAction.value = null;
  drawerOpen.value = false;
}

async function sendText(rawText: string) {
  const text = rawText.trim();
  if (!text || streaming.value) return;

  errorMessage.value = null;
  lastFailedInput.value = null;
  pendingAction.value = null;

  let sessionId = activeSessionId.value;
  if (!sessionId) {
    try {
      sessionId = await createSession();
      activeSessionId.value = sessionId;
      sessions.value.unshift({
        sessionId,
        name: text.slice(0, 40),
        lastMessagePreview: text,
        updatedAt: new Date().toISOString()
      });
      messagesBySession.value[sessionId] = [];
    } catch (err) {
      errorMessage.value = err instanceof Error ? err.message : 'Unable to start chat session.';
      lastFailedInput.value = text;
      return;
    }
  }

  const list = messagesBySession.value[sessionId] ?? [];
  const userMsg: UiMessage = {
    id: `user-${Date.now()}`,
    role: 'user',
    text,
    timestamp: new Date().toISOString()
  };
  const assistantMsg: UiMessage = {
    id: `bot-${Date.now()}`,
    role: 'Product',
    text: '',
    timestamp: new Date().toISOString()
  };
  list.push(userMsg, assistantMsg);
  messagesBySession.value[sessionId] = [...list];
  draft.value = '';
  await scrollToBottom();

  streaming.value = true;
  abortController = new AbortController();

  try {
    await streamCompletion(
      sessionId,
      text,
      {
        onAgent: (agent) => {
          assistantMsg.role = agent;
        },
        onToken: (delta) => {
          assistantMsg.text += delta;
          scrollToBottom();
        },
        onPendingAction: (action) => {
          pendingAction.value = action;
        },
        onDone: (done) => {
          assistantMsg.role = done.agent || assistantMsg.role;
          if (!assistantMsg.text && done.text) {
            assistantMsg.text = done.text;
          }
          assistantMsg.timestamp = done.timestamp || assistantMsg.timestamp;
          const s = sessions.value.find((item) => item.sessionId === sessionId);
          if (s) {
            s.lastMessagePreview = assistantMsg.text.slice(0, 100);
            s.updatedAt = assistantMsg.timestamp;
          }
        },
        onError: (msg) => {
          errorMessage.value = msg;
          lastFailedInput.value = text;
        }
      },
      abortController.signal
    );
  } catch (err) {
    if ((err as Error).name !== 'AbortError') {
      errorMessage.value = err instanceof Error ? err.message : 'Failed to send message.';
      lastFailedInput.value = text;
    }
  } finally {
    streaming.value = false;
    abortController = null;
    await scrollToBottom();
  }
}

function stopGeneration() {
  abortController?.abort();
}

function confirmPendingAction(answer: 'yes' | 'no') {
  pendingAction.value = null;
  sendText(answer);
}

function retryLast() {
  if (lastFailedInput.value) {
    const retryText = lastFailedInput.value;
    lastFailedInput.value = null;
    sendText(retryText);
  } else {
    loadInitialSessions();
  }
}

async function confirmDeleteSession() {
  const target = deleteTargetId.value;
  if (!target) return;
  deleteTargetId.value = null;
  try {
    await deleteSession(target);
    sessions.value = sessions.value.filter((s) => s.sessionId !== target);
    delete messagesBySession.value[target];
    if (activeSessionId.value === target) {
      activeSessionId.value = sessions.value[0]?.sessionId ?? null;
      if (activeSessionId.value) {
        await selectSession(activeSessionId.value);
      }
    }
  } catch (err) {
    errorMessage.value = err instanceof Error ? err.message : 'Unable to delete session.';
  }
}

function handleKeydown(e: KeyboardEvent) {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault();
    sendText(draft.value);
  }
}

function handleGlobalKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape') {
    drawerOpen.value = false;
    deleteTargetId.value = null;
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleGlobalKeydown);
  loadInitialSessions();
});

onUnmounted(() => {
  window.removeEventListener('keydown', handleGlobalKeydown);
  abortController?.abort();
});
</script>

<template>
  <div class="app-shell">
    <aside
      id="sidebar"
      class="sidebar"
      :class="{ open: drawerOpen }"
      aria-label="Conversation history"
    >
      <div class="sidebar-header">
        <h1 class="brand-title">Shopping Assistant</h1>
        <button
          type="button"
          class="btn btn-primary"
          @click="startNewDraftChat"
        >
          + New chat
        </button>
      </div>

      <div v-if="loadingSessions" class="status-note">Loading conversations...</div>
      <div v-else-if="sessions.length === 0" class="status-note">
        No saved conversations yet. Send a message to start.
      </div>

      <ul v-else class="session-list">
        <li
          v-for="session in sessions"
          :key="session.sessionId"
          class="session-item"
          :class="{ active: session.sessionId === activeSessionId }"
        >
          <button
            type="button"
            class="session-select"
            @click="selectSession(session.sessionId)"
          >
            <span class="session-title">{{ session.name || 'New chat' }}</span>
            <span v-if="session.lastMessagePreview" class="session-preview">
              {{ session.lastMessagePreview }}
            </span>
          </button>
          <button
            type="button"
            class="btn-icon"
            :aria-label="`Delete conversation ${session.name || session.sessionId}`"
            @click="deleteTargetId = session.sessionId"
          >
            &times;
          </button>
        </li>
      </ul>
    </aside>

    <div
      v-if="drawerOpen"
      class="backdrop"
      aria-hidden="true"
      @click="drawerOpen = false"
    ></div>

    <main class="chat-main">
      <header class="chat-header">
        <button
          type="button"
          class="btn-menu"
          aria-controls="sidebar"
          :aria-expanded="drawerOpen"
          aria-label="Toggle conversation sidebar"
          @click="drawerOpen = !drawerOpen"
        >
          &#9776;
        </button>
        <h2 class="chat-title">{{ activeSession?.name || 'New Conversation' }}</h2>
      </header>

      <div
        v-if="errorMessage"
        class="error-toast"
        role="alert"
      >
        <span>{{ errorMessage }}</span>
        <div class="toast-actions">
          <button type="button" class="btn btn-secondary" @click="retryLast">Retry</button>
          <button
            type="button"
            class="btn-icon"
            aria-label="Dismiss error"
            @click="errorMessage = null"
          >
            &times;
          </button>
        </div>
      </div>

      <section
        ref="threadRef"
        class="message-thread"
        aria-label="Chat messages"
        aria-live="polite"
      >
        <div v-if="loadingMessages" class="status-note">Loading messages...</div>
        <div v-else-if="activeMessages.length === 0" class="empty-state">
          <p>Ask about products, place an order, or request a refund.</p>
        </div>

        <article
          v-for="msg in activeMessages"
          :key="msg.id"
          class="message-bubble"
          :class="msg.role === 'user' ? 'user' : 'assistant'"
        >
          <div class="message-meta">
            <span v-if="msg.role !== 'user'" class="agent-badge">{{ msg.role }} Agent</span>
            <span v-else class="user-label">You</span>
            <time v-if="msg.timestamp" class="timestamp">{{ formatTimestamp(msg.timestamp) }}</time>
          </div>
          <SafeMarkdown v-if="msg.role !== 'user'" :content="msg.text || '...'" />
          <p v-else class="user-text">{{ msg.text }}</p>
        </article>
      </section>

      <div v-if="pendingAction" class="pending-banner" role="region" aria-label="Action confirmation">
        <p>{{ pendingAction.summary }}</p>
        <div class="pending-actions">
          <button type="button" class="btn btn-primary" @click="confirmPendingAction('yes')">
            Confirm
          </button>
          <button type="button" class="btn btn-secondary" @click="confirmPendingAction('no')">
            Cancel
          </button>
        </div>
      </div>

      <form class="composer" @submit.prevent="sendText(draft)">
        <label for="chat-input" class="sr-only">Message input</label>
        <textarea
          id="chat-input"
          v-model="draft"
          rows="2"
          placeholder="Ask a question... (Enter to send, Shift+Enter for new line)"
          :disabled="streaming"
          @keydown="handleKeydown"
        ></textarea>
        <div class="composer-actions">
          <button
            v-if="streaming"
            type="button"
            class="btn btn-secondary"
            @click="stopGeneration"
          >
            Stop
          </button>
          <button
            v-else
            type="submit"
            class="btn btn-primary"
            :disabled="!draft.trim()"
          >
            Send
          </button>
        </div>
      </form>
    </main>

    <div
      v-if="deleteTargetId"
      class="dialog-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="delete-dialog-title"
    >
      <div class="dialog-box">
        <h3 id="delete-dialog-title">Delete conversation?</h3>
        <p>This will permanently remove the conversation and its transcript.</p>
        <div class="dialog-actions">
          <button type="button" class="btn btn-secondary" @click="deleteTargetId = null">Cancel</button>
          <button type="button" class="btn btn-danger" @click="confirmDeleteSession">Delete</button>
        </div>
      </div>
    </div>
  </div>
</template>
