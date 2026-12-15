import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { BookOpen, Leaf, Loader2, Send, UserRound } from 'lucide-react';
import { api, type CmsEntry, type DirectoryPerson, type UserAccess } from './api.ts';

const CHAT_IMAGE =
  'https://images.unsplash.com/photo-1441974231531-c6227db76b6e?auto=format&fit=crop&w=2000&q=80';
const FOREST_BACKGROUND = `linear-gradient(180deg, rgba(16,36,28,0.72), rgba(16,36,28,0.82)), url(${CHAT_IMAGE})`;

interface Message {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  citations?: string[];
  timestamp: string;
}

function localTime() {
  return new Date().toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
}

export default function App() {
  const [users, setUsers] = useState<UserAccess[]>([]);
  const [persons, setPersons] = useState<DirectoryPerson[]>([]);
  const [entries, setEntries] = useState<CmsEntry[]>([]);
  const [storeNote, setStoreNote] = useState<string | null>(null);
  const [indexNote, setIndexNote] = useState<string | null>(null);
  const [indexing, setIndexing] = useState(false);
  const [messages, setMessages] = useState<Message[]>([
    {
      id: 'welcome',
      role: 'assistant',
      content:
        'Store operational, directory, and policy records first. Then index them into PostgreSQL. After that, ask why someone can or cannot reach an application.',
      timestamp: localTime(),
    },
  ]);
  const [question, setQuestion] = useState('');
  const [department, setDepartment] = useState('');
  const [asking, setAsking] = useState(false);
  const [panel, setPanel] = useState<'dialogue' | 'store'>('dialogue');
  const bottomRef = useRef<HTMLDivElement>(null);

  const refresh = async () => {
    const [nextUsers, nextPersons, nextEntries] = await Promise.all([
      api.users(),
      api.persons(),
      api.entries(),
    ]);
    setUsers(nextUsers);
    setPersons(nextPersons);
    setEntries(nextEntries);
  };

  useEffect(() => {
    refresh().catch((error: Error) => setStoreNote(error.message));
  }, []);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, asking]);

  const onSave = async (work: () => Promise<unknown>, done: string) => {
    setStoreNote(null);
    try {
      await work();
      await refresh();
      setStoreNote(done);
    } catch (error) {
      setStoreNote(error instanceof Error ? error.message : 'Save failed');
    }
  };

  const indexRecords = async () => {
    setIndexing(true);
    setIndexNote(null);
    try {
      const report = await api.index();
      setIndexNote(
        `Indexed ${report.chunks} chunk(s): PostgreSQL ${report.postgresql}, LDAP ${report.ldap}, Contentful ${report.contentful}.`,
      );
    } catch (error) {
      setIndexNote(error instanceof Error ? error.message : 'Index failed');
    } finally {
      setIndexing(false);
    }
  };

  const ask = async (event: FormEvent) => {
    event.preventDefault();
    if (!question.trim() || asking) return;
    const content = question.trim();
    setMessages((prev) => [
      ...prev,
      { id: crypto.randomUUID(), role: 'user', content, timestamp: localTime() },
    ]);
    setQuestion('');
    setAsking(true);
    try {
      const reply = await api.chat(content, department);
      setMessages((prev) => [
        ...prev,
        {
          id: crypto.randomUUID(),
          role: 'assistant',
          content: reply.reply,
          citations: reply.citations,
          timestamp: localTime(),
        },
      ]);
    } catch (error) {
      setMessages((prev) => [
        ...prev,
        {
          id: crypto.randomUUID(),
          role: 'assistant',
          content: error instanceof Error ? error.message : 'The assistant is unavailable.',
          timestamp: localTime(),
        },
      ]);
    } finally {
      setAsking(false);
    }
  };

  if (panel === 'store') {
    return (
      <section
        className="relative min-h-screen bg-[#14352c] bg-cover bg-center text-[#f4efe4]"
        style={{ backgroundImage: FOREST_BACKGROUND }}
      >
        <div className="relative z-10 mx-auto flex min-h-screen max-w-3xl flex-col gap-5 p-5 md:p-8">
          <header className="flex flex-wrap items-start justify-between gap-3">
            <div>
              <p className="text-[11px] uppercase tracking-[0.22em] text-[#d7ece4]">Store</p>
              <h1 className="mt-1 font-serif text-3xl">Source records</h1>
              <p className="mt-2 max-w-xl text-sm leading-relaxed text-[#d7ece4]">
                Write PostgreSQL operational state, the MySQL LDAP simulation, and the MySQL Contentful simulation before any embedding runs.
              </p>
            </div>
            <button
              type="button"
              onClick={() => setPanel('dialogue')}
              className="rounded-xl bg-[#f4efe4] px-4 py-2 text-sm font-semibold text-[#1f6f5b]"
            >
              Back to the assistant
            </button>
          </header>

          <UserForm
            onSubmit={(body) => onSave(() => api.saveUser(body), 'Saved the PostgreSQL user.')}
          />
          <PersonForm
            onSubmit={(body) => onSave(() => api.savePerson(body), 'Saved the LDAP simulation person.')}
          />
          <EntryForm
            onSubmit={(body) => onSave(() => api.saveEntry(body), 'Saved the Contentful simulation entry.')}
          />

          <div className="rounded-2xl bg-[#f4efe4]/95 p-4 text-sm text-[#2c2416]">
            <p>{users.length} user rows · {persons.length} directory people · {entries.length} CMS entries</p>
            {storeNote && <p className="mt-2 text-[#6d5c45]">{storeNote}</p>}
            <button
              type="button"
              onClick={indexRecords}
              disabled={indexing}
              className="mt-3 w-full rounded-xl bg-[#1f6f5b] px-4 py-2.5 text-sm font-semibold text-[#f4efe4] disabled:opacity-50"
            >
              {indexing ? 'Indexing…' : 'Index into pgvector'}
            </button>
            {indexNote && <p className="mt-2">{indexNote}</p>}
          </div>

          <StoredLists users={users} persons={persons} entries={entries} />
        </div>
      </section>
    );
  }

  return (
    <div className="min-h-screen bg-[#f3ecdf] text-[#2c2416]">
      <section
        className="relative flex min-h-screen flex-col bg-[#14352c] bg-cover bg-center"
        style={{ backgroundImage: FOREST_BACKGROUND }}
      >
        <div className="relative z-10 mx-auto flex min-h-screen w-full max-w-3xl flex-col p-5 md:p-8">
        <header className="flex flex-wrap items-center justify-between gap-3 text-[#f4efe4]">
          <div className="flex items-center gap-3">
            <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-[#1f6f5b] shadow-lg">
              <Leaf className="h-6 w-6" />
            </div>
            <div>
              <h2 className="font-serif text-2xl">Access assistant</h2>
              <p className="text-xs text-[#d7ece4]">Spring AI · PostgreSQL pgvector · grounded answers</p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => setPanel('store')}
            className="rounded-xl bg-[#f4efe4] px-4 py-2 text-sm font-semibold text-[#1f6f5b]"
          >
            Open store
          </button>
        </header>
        <div className="mt-5 rounded-2xl bg-[#f4efe4]/95 px-4 py-3 text-sm text-[#2c2416]">
          <p>Prepare source records first. Store them, then index, before you ask.</p>
          {storeNote && <p className="mt-2 text-[#6d5c45]">{storeNote}</p>}
        </div>

        <main className="mt-5 flex-1 space-y-4 overflow-y-auto pb-4">
          {messages.map((message) => {
            const mine = message.role === 'user';
            return (
              <div key={message.id} className={`flex items-start gap-3 ${mine ? 'flex-row-reverse' : ''}`}>
                <div className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full ${mine ? 'bg-[#1f6f5b] text-[#f4efe4]' : 'bg-[#f4efe4] text-[#1f6f5b]'}`}>
                  {mine ? <UserRound className="h-4 w-4" /> : <BookOpen className="h-4 w-4" />}
                </div>
                <div className={`max-w-[78%] rounded-2xl px-4 py-3 text-sm leading-relaxed shadow-md ${mine ? 'rounded-tr-sm bg-[#1f6f5b] text-[#f4efe4]' : 'rounded-tl-sm bg-[#f4efe4] text-[#2c2416]'}`}>
                  <p className="whitespace-pre-wrap">{message.content}</p>
                  {message.citations && message.citations.length > 0 && (
                    <p className="mt-2 text-[11px] text-[#6d5c45]">{message.citations.join(' · ')}</p>
                  )}
                  <span className={`mt-1.5 block text-[10px] ${mine ? 'text-right text-[#d7ece4]' : 'text-[#8a7760]'}`}>{message.timestamp}</span>
                </div>
              </div>
            );
          })}
          {asking && (
            <div className="flex items-center gap-2 text-sm text-[#f4efe4]">
              <Loader2 className="h-4 w-4 animate-spin" />
              Searching pgvector and writing a grounded answer…
            </div>
          )}
          <div ref={bottomRef} />
        </main>

        <form onSubmit={ask} className="mt-4 flex flex-col gap-2 rounded-3xl bg-[#f4efe4]/95 p-3 shadow-xl">
          <input
            value={department}
            onChange={(event) => setDepartment(event.target.value)}
            placeholder="Optional department filter, for example Marketing"
            className="rounded-xl border border-[#e4d3b8] bg-white px-3 py-2 text-sm outline-none focus:border-[#1f6f5b]"
          />
          <div className="flex gap-2">
            <input
              value={question}
              onChange={(event) => setQuestion(event.target.value)}
              placeholder="Ask why access was granted or denied…"
              className="flex-1 rounded-xl border border-[#e4d3b8] bg-white px-3 py-3 text-sm outline-none focus:border-[#1f6f5b]"
            />
            <button
              type="submit"
              disabled={asking || !question.trim()}
              className="flex items-center gap-2 rounded-xl bg-[#1f6f5b] px-4 text-sm font-semibold text-[#f4efe4] disabled:opacity-40"
            >
              Send <Send className="h-4 w-4" />
            </button>
          </div>
        </form>
        </div>
      </section>
    </div>
  );
}

function UserForm({ onSubmit }: { onSubmit: (body: unknown) => Promise<void> }) {
  const [userId, setUserId] = useState('');
  const [email, setEmail] = useState('');
  const [status, setStatus] = useState('Active');
  const [lastLogin, setLastLogin] = useState('');
  const [appName, setAppName] = useState('');
  const [accessLevel, setAccessLevel] = useState('');

  return (
    <FormCard title="PostgreSQL · users and app access" onSubmit={async (event) => {
      event.preventDefault();
      await onSubmit({
        userId: Number(userId),
        email,
        status,
        lastLogin: lastLogin || null,
        appName,
        accessLevel,
      });
    }}>
      <Field label="User id" value={userId} onChange={setUserId} />
      <Field label="Email" value={email} onChange={setEmail} />
      <Field label="Status" value={status} onChange={setStatus} />
      <Field label="Last login (ISO-8601, optional)" value={lastLogin} onChange={setLastLogin} />
      <Field label="App name" value={appName} onChange={setAppName} />
      <Field label="Access level" value={accessLevel} onChange={setAccessLevel} />
    </FormCard>
  );
}

function PersonForm({ onSubmit }: { onSubmit: (body: unknown) => Promise<void> }) {
  const [samAccountName, setSamAccountName] = useState('');
  const [email, setEmail] = useState('');
  const [department, setDepartment] = useState('');
  const [title, setTitle] = useState('');
  const [ouName, setOuName] = useState('');
  const [groups, setGroups] = useState('');

  return (
    <FormCard title="MySQL · LDAP simulation" onSubmit={async (event) => {
      event.preventDefault();
      await onSubmit({
        samAccountName,
        email,
        department,
        title,
        ouName,
        groups: groups.split(',').map((group) => group.trim()).filter(Boolean),
      });
    }}>
      <Field label="sAMAccountName" value={samAccountName} onChange={setSamAccountName} />
      <Field label="Email" value={email} onChange={setEmail} />
      <Field label="Department" value={department} onChange={setDepartment} />
      <Field label="Title" value={title} onChange={setTitle} />
      <Field label="OU name" value={ouName} onChange={setOuName} />
      <Field label="Groups, comma-separated" value={groups} onChange={setGroups} />
    </FormCard>
  );
}

function EntryForm({ onSubmit }: { onSubmit: (body: unknown) => Promise<void> }) {
  const [id, setId] = useState('');
  const [contentType, setContentType] = useState('accessPolicy');
  const [title, setTitle] = useState('');
  const [body, setBody] = useState('');
  const [departmentScope, setDepartmentScope] = useState('Global');
  const [published, setPublished] = useState(true);

  return (
    <FormCard title="MySQL · Contentful simulation" onSubmit={async (event) => {
      event.preventDefault();
      await onSubmit({ id, contentType, title, body, departmentScope, published });
    }}>
      <Field label="Entry id" value={id} onChange={setId} />
      <label className="block text-xs text-[#6d5c45]">
        Content type
        <select
          value={contentType}
          onChange={(event) => setContentType(event.target.value)}
          className="mt-1 w-full rounded-lg border border-[#e4d3b8] bg-white px-3 py-2 text-sm text-[#2c2416] outline-none focus:border-[#1f6f5b]"
        >
          <option value="accessPolicy">accessPolicy</option>
          <option value="onboardingGuide">onboardingGuide</option>
        </select>
      </label>
      <Field label="Title" value={title} onChange={setTitle} />
      <label className="block text-xs text-[#6d5c45]">
        Body
        <textarea
          value={body}
          onChange={(event) => setBody(event.target.value)}
          rows={3}
          className="mt-1 w-full rounded-lg border border-[#e4d3b8] bg-white px-3 py-2 text-sm text-[#2c2416] outline-none focus:border-[#1f6f5b]"
        />
      </label>
      <Field label="Department scope" value={departmentScope} onChange={setDepartmentScope} />
      <label className="flex items-center gap-2 text-xs text-[#6d5c45]">
        <input type="checkbox" checked={published} onChange={(event) => setPublished(event.target.checked)} />
        Published (Delivery API)
      </label>
    </FormCard>
  );
}

function FormCard({
  title,
  onSubmit,
  children,
}: {
  title: string;
  onSubmit: (event: FormEvent) => Promise<void>;
  children: ReactNode;
}) {
  return (
    <form onSubmit={onSubmit} className="animate-fadeIn space-y-2 rounded-2xl bg-[#f4efe4]/95 p-4 text-[#2c2416]">
      <h3 className="text-sm font-semibold">{title}</h3>
      {children}
      <button type="submit" className="rounded-lg bg-[#1f6f5b] px-3 py-2 text-xs font-semibold text-[#f4efe4]">
        Save record
      </button>
    </form>
  );
}

function Field({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) {
  return (
    <label className="block text-xs text-[#6d5c45]">
      {label}
      <input
        value={value}
        onChange={(event) => onChange(event.target.value)}
        className="mt-1 w-full rounded-lg border border-[#e4d3b8] bg-white px-3 py-2 text-sm text-[#2c2416] outline-none focus:border-[#1f6f5b]"
      />
    </label>
  );
}

function StoredLists({
  users,
  persons,
  entries,
}: {
  users: UserAccess[];
  persons: DirectoryPerson[];
  entries: CmsEntry[];
}) {
  return (
    <div className="space-y-3 rounded-2xl bg-[#f4efe4]/95 p-4 text-xs text-[#2c2416]">
      <List title="PostgreSQL">
        {users.map((user) => (
          <li key={`${user.userId}-${user.appName ?? 'none'}`}>{user.email} · {user.status} · {user.appName ?? 'no app'}</li>
        ))}
      </List>
      <List title="LDAP simulation">
        {persons.map((person) => (
          <li key={person.samAccountName}>{person.samAccountName} · {person.department} · {person.groups.join(', ') || 'no groups'}</li>
        ))}
      </List>
      <List title="Contentful simulation">
        {entries.map((entry) => (
          <li key={entry.id}>{entry.title} · {entry.published ? 'published' : 'draft'}</li>
        ))}
      </List>
    </div>
  );
}

function List({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div>
      <p className="mb-1 font-semibold text-[#1f6f5b]">{title}</p>
      <ul className="space-y-1">{children}</ul>
    </div>
  );
}
