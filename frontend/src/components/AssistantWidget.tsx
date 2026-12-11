
import { useEffect, useId, useRef, useState } from 'react';
import { CloseIcon, SparklesIcon } from './icons';

interface ChatMessage {
  role: 'user' | 'assistant';
  text: string;
  aiGenerated?: boolean;
}

interface ChatResponse {
  answer: string;
  aiGenerated: boolean;
}

const suggestions = [
  'Where can I cut costs?',
  'What renews this month?',
  'Do I have overlapping services?',
];

export default function AssistantWidget() {
  const [open, setOpen] = useState(false);
  const [message, setMessage] = useState('');
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  const launcherRef = useRef<HTMLButtonElement>(null);
  const closeRef = useRef<HTMLButtonElement>(null);
  const messagesEndRef = useRef<HTMLDivElement>(null);
  const titleId = useId();

  useEffect(() => {
    if (!open) return;

    closeRef.current?.focus();

    function onKey(e: KeyboardEvent) {
      if (e.key === 'Escape') {
        setOpen(false);
        launcherRef.current?.focus();
      }
    }

    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [open]);

  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, loading]);

  function close() {
    setOpen(false);
    launcherRef.current?.focus();
  }

  async function sendMessage(text = message) {
    const question = text.trim();

    if (!question || loading) return;

    if (question.length > 1000) {
      setError('Your question cannot exceed 1000 characters.');
      return;
    }

    setMessage('');
    setError('');

    setMessages(previous => [
      ...previous,
      { role: 'user', text: question },
    ]);

    setLoading(true);

    try {
      const response = await fetch('/api/ai/chat', {
        method: 'POST',
        credentials: 'same-origin',
        headers: {
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ question }),
      });

      if (response.status === 401) {
        throw new Error('Your session expired. Please sign in again.');
      }

      if (!response.ok) {
        throw new Error(
            'The AI assistant is temporarily unavailable. Please try again.'
        );
      }

      const data: ChatResponse = await response.json();

      setMessages(previous => [
        ...previous,
        {
          role: 'assistant',
          text: data.answer,
          aiGenerated: data.aiGenerated,
        },
      ]);
    } catch (err) {
      setError(
          err instanceof Error
              ? err.message
              : 'Something went wrong. Please try again.'
      );
    } finally {
      setLoading(false);
    }
  }

  return (
      <div className="fixed bottom-5 right-5 z-20 flex flex-col items-end gap-3">
        {open && (
            <section
                role="dialog"
                aria-labelledby={titleId}
                className="w-[min(22rem,calc(100vw-2.5rem))] rounded-2xl bg-white dark:bg-slate-900 shadow-xl ring-1 ring-slate-900/10 dark:ring-white/10"
            >
              <header className="flex items-center justify-between gap-3 border-b border-slate-200 dark:border-slate-800 px-4 py-3">
                <div className="flex items-center gap-2">
              <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-indigo-50 dark:bg-indigo-500/15 text-indigo-600 dark:text-indigo-400">
                <SparklesIcon className="h-4.5 w-4.5" />
              </span>

                  <h2
                      id={titleId}
                      className="text-sm font-semibold text-slate-900 dark:text-slate-100"
                  >
                    Spending assistant
                  </h2>

                  <span className="rounded-full bg-green-50 dark:bg-green-500/10 px-2 py-0.5 text-[11px] font-semibold text-green-800 dark:text-green-300">
                AI
              </span>
                </div>

                <button
                    ref={closeRef}
                    type="button"
                    onClick={close}
                    aria-label="Close assistant"
                    className="rounded-md p-1 text-slate-500 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-slate-100 focus-visible:outline-2 focus-visible:outline-indigo-600 dark:focus-visible:outline-indigo-400"
                >
                  <CloseIcon className="h-5 w-5" />
                </button>
              </header>

              <div className="max-h-80 overflow-y-auto px-4 py-4">
                {messages.length === 0 && (
                    <>
                      <p className="text-sm text-slate-600 dark:text-slate-400">
                        Ask me about your subscriptions, spending, renewals, and ways
                        to save money.
                      </p>

                      <p className="mt-4 text-xs font-semibold uppercase tracking-wide text-slate-500 dark:text-slate-400">
                        Try asking
                      </p>

                      <ul className="mt-2 flex flex-wrap gap-2">
                        {suggestions.map(s => (
                            <li key={s}>
                              <button
                                  type="button"
                                  disabled={loading}
                                  onClick={() => sendMessage(s)}
                                  className="rounded-full bg-slate-100 dark:bg-slate-800 px-3 py-1.5 text-xs text-slate-600 dark:text-slate-400 hover:bg-indigo-50 dark:hover:bg-indigo-500/15 hover:text-indigo-700 dark:hover:text-indigo-300 disabled:opacity-50"
                              >
                                {s}
                              </button>
                            </li>
                        ))}
                      </ul>
                    </>
                )}

                <div className="mt-3 space-y-3">
                  {messages.map((item, index) => (
                      <div
                          key={index}
                          className={`rounded-xl px-3 py-2 text-sm ${
                              item.role === 'user'
                                  ? 'ml-6 bg-indigo-600 text-white'
                                  : 'mr-4 bg-slate-100 dark:bg-slate-800 text-slate-800 dark:text-slate-200'
                          }`}
                      >
                        <p className="whitespace-pre-wrap">{item.text}</p>

                        {item.role === 'assistant' && item.aiGenerated && (
                            <p className="mt-2 text-[10px] text-slate-500 dark:text-slate-400">
                              AI-generated
                            </p>
                        )}
                      </div>
                  ))}

                  {loading && (
                      <p className="text-xs text-slate-500 dark:text-slate-400">
                        AI is thinking...
                      </p>
                  )}

                  <div ref={messagesEndRef} />
                </div>

                {error && (
                    <p role="alert" className="mt-3 text-xs text-red-600 dark:text-red-400">
                      {error}
                    </p>
                )}
              </div>

              <form
                  className="flex gap-2 border-t border-slate-200 dark:border-slate-800 p-3"
                  onSubmit={e => {
                    e.preventDefault();
                    sendMessage();
                  }}
              >
                <label htmlFor={`${titleId}-input`} className="sr-only">
                  Message
                </label>

                <input
                    id={`${titleId}-input`}
                    value={message}
                    onChange={e => setMessage(e.target.value)}
                    maxLength={1000}
                    disabled={loading}
                    placeholder="Ask about your subscriptions..."
                    className="min-w-0 flex-1 rounded-lg border border-slate-200 dark:border-slate-800 bg-white dark:bg-slate-800/50 px-3 py-2 text-sm text-slate-900 dark:text-slate-100 placeholder:text-slate-400 dark:placeholder:text-slate-500 focus:outline-indigo-600 disabled:opacity-50"
                />

                <button
                    type="submit"
                    disabled={loading || !message.trim()}
                    className="rounded-lg bg-indigo-600 px-3 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-40"
                >
                  Send
                </button>
              </form>
            </section>
        )}

        <button
            ref={launcherRef}
            type="button"
            onClick={() => (open ? close() : setOpen(true))}
            aria-expanded={open}
            className="flex items-center gap-2 rounded-full bg-indigo-600 py-3 pl-4 pr-5 text-sm font-semibold text-white shadow-lg shadow-indigo-600/30 transition-colors hover:bg-indigo-700 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-indigo-600"
        >
          <SparklesIcon className="h-5 w-5" />
          Ask AI
        </button>
      </div>
  );
}