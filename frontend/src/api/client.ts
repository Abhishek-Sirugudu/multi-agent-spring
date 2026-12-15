export interface ChatSessionDto {
  sessionId: string;
  name?: string;
  activeAgent?: string;
  lastMessagePreview?: string;
  updatedAt?: string;
}

export interface ChatMessageDto {
  role: string;
  text: string;
  timestamp?: string;
}

export interface PendingActionEvent {
  token: string;
  summary: string;
}

export interface DoneEvent {
  sessionId: string;
  agent: string;
  text: string;
  timestamp: string;
}

export interface StreamHandlers {
  onAgent: (agent: string) => void;
  onToken: (delta: string) => void;
  onPendingAction: (action: PendingActionEvent) => void;
  onDone: (done: DoneEvent) => void;
  onError: (message: string) => void;
}

export function getXsrfToken(): string {
  const match = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]*)/);
  return match ? decodeURIComponent(match[1]) : '';
}

function mutatingHeaders(): Record<string, string> {
  const headers: Record<string, string> = { 'Content-Type': 'application/json' };
  const xsrf = getXsrfToken();
  if (xsrf) {
    headers['X-XSRF-TOKEN'] = xsrf;
  }
  return headers;
}

function handleAuthRedirect(res: Response): void {
  if (res.status === 401) {
    window.location.assign('/oauth2/authorization/oidc');
    throw new Error('Authentication required');
  }
}

export async function listSessions(): Promise<ChatSessionDto[]> {
  const res = await fetch('/api/chat/sessions', { credentials: 'same-origin' });
  handleAuthRedirect(res);
  if (!res.ok) throw new Error(`Failed to load sessions (${res.status})`);
  return res.json();
}

export async function createSession(): Promise<string> {
  const res = await fetch('/api/chat/sessions', {
    method: 'POST',
    headers: mutatingHeaders(),
    credentials: 'same-origin'
  });
  handleAuthRedirect(res);
  if (!res.ok) throw new Error(`Failed to create session (${res.status})`);
  return res.text();
}

export async function getMessages(sessionId: string, lastN = 50): Promise<ChatMessageDto[]> {
  const res = await fetch(`/api/chat/sessions/${encodeURIComponent(sessionId)}/messages?lastN=${lastN}`, {
    credentials: 'same-origin'
  });
  handleAuthRedirect(res);
  if (!res.ok) throw new Error(`Failed to load messages (${res.status})`);
  return res.json();
}

export async function deleteSession(sessionId: string): Promise<void> {
  const res = await fetch(`/api/chat/sessions/${encodeURIComponent(sessionId)}`, {
    method: 'DELETE',
    headers: mutatingHeaders(),
    credentials: 'same-origin'
  });
  handleAuthRedirect(res);
  if (!res.ok) throw new Error(`Failed to delete session (${res.status})`);
}

export async function streamCompletion(
  sessionId: string,
  input: string,
  handlers: StreamHandlers,
  signal?: AbortSignal
): Promise<void> {
  const res = await fetch(
    `/api/chat/sessions/${encodeURIComponent(sessionId)}/stream?input=${encodeURIComponent(input)}`,
    {
      method: 'POST',
      headers: mutatingHeaders(),
      credentials: 'same-origin',
      signal
    }
  );
  handleAuthRedirect(res);
  if (res.status === 429) {
    const retry = res.headers.get('Retry-After') || '60';
    throw new Error(`Rate limit exceeded. Please wait ${retry}s before trying again.`);
  }
  if (!res.ok || !res.body) {
    throw new Error(`Request failed (${res.status})`);
  }

  const reader = res.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  let currentEvent = 'message';

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });

    const lines = buffer.split(/\r?\n/);
    buffer = lines.pop() ?? '';

    for (const line of lines) {
      if (line.startsWith('event:')) {
        currentEvent = line.slice(6).trim();
      } else if (line.startsWith('data:')) {
        const rawData = line.slice(5).trim();
        if (!rawData) continue;
        try {
          const parsed = JSON.parse(rawData);
          if (currentEvent === 'agent' && parsed.agent) {
            handlers.onAgent(parsed.agent);
          } else if (currentEvent === 'token' && typeof parsed.token === 'string') {
            handlers.onToken(parsed.token);
          } else if (currentEvent === 'pending-action' && parsed.token) {
            handlers.onPendingAction(parsed as PendingActionEvent);
          } else if (currentEvent === 'done') {
            handlers.onDone(parsed as DoneEvent);
          } else if (currentEvent === 'error') {
            handlers.onError(parsed.message || 'Streaming error');
          }
        } catch {
          // ignore malformed partial chunk
        }
      } else if (line === '') {
        currentEvent = 'message';
      }
    }
  }
}
