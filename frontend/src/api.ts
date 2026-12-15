const API_BASE = 'http://localhost:8080/api';

export interface UserAccess {
  userId: number;
  email: string;
  status: string;
  lastLogin: string | null;
  appName: string | null;
  accessLevel: string | null;
}

export interface DirectoryPerson {
  samAccountName: string;
  email: string;
  department: string;
  title: string;
  ouName: string;
  groups: string[];
}

export interface CmsEntry {
  id: string;
  contentType: string;
  title: string;
  body: string;
  departmentScope: string;
  published: boolean;
}

export interface IndexReport {
  chunks: number;
  postgresql: number;
  ldap: number;
  contentful: number;
}

export interface ChatReply {
  reply: string;
  timestamp: string;
  citations: string[];
}

async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const res = await fetch(`${API_BASE}${path}`, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...(init?.headers ?? {}) },
  });
  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const body = (await res.json()) as { error?: string };
      if (body.error) message = body.error;
    } catch {
      /* keep the status message */
    }
    throw new Error(message);
  }
  return (await res.json()) as T;
}

export const api = {
  users: () => request<UserAccess[]>('/records/users'),
  saveUser: (body: unknown) => request<UserAccess>('/records/users', { method: 'POST', body: JSON.stringify(body) }),
  persons: () => request<DirectoryPerson[]>('/records/persons'),
  savePerson: (body: unknown) =>
    request<DirectoryPerson>('/records/persons', { method: 'POST', body: JSON.stringify(body) }),
  entries: () => request<CmsEntry[]>('/records/entries'),
  saveEntry: (body: unknown) => request<CmsEntry>('/records/entries', { method: 'POST', body: JSON.stringify(body) }),
  index: () => request<IndexReport>('/rag/index', { method: 'POST', body: '{}' }),
  chat: (message: string, department: string) =>
    request<ChatReply>('/chat', {
      method: 'POST',
      body: JSON.stringify({ message, department: department.trim() || null }),
    }),
};
