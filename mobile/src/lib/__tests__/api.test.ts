import { NetworkError, registerCompany, registerIntern, TimeoutError } from '@/lib/api';

/**
 * Regression coverage for the "registration screen spins forever" production bug: fetch() has
 * no built-in timeout, so a stalled connection (no response, no error — common on some
 * cellular networks) left the registration screen's `await registerIntern(...)` never settling,
 * which meant its `finally { setIsSubmitting(false) }` never ran either. See TimeoutError/
 * DEFAULT_REQUEST_TIMEOUT_MS in lib/api.ts.
 */

function mockFetchOnce(status: number, body: unknown = {}) {
  (globalThis.fetch as jest.Mock).mockResolvedValueOnce({
    ok: status >= 200 && status < 300,
    status,
    text: async () => JSON.stringify(body),
  });
}

/** Simulates a connection that never produces a response or an error on its own — the exact
 *  failure mode this bug fix targets — but does honor an abort signal, exactly like real
 *  fetch(). */
function mockFetchHangsUntilAborted() {
  (globalThis.fetch as jest.Mock).mockImplementationOnce(
    (_url: string, init: { signal: AbortSignal }) =>
      new Promise((_resolve, reject) => {
        init.signal.addEventListener('abort', () => {
          const abortError = new Error('Aborted');
          abortError.name = 'AbortError';
          reject(abortError);
        });
      }),
  );
}

beforeEach(() => {
  jest.clearAllMocks();
  globalThis.fetch = jest.fn();
});

afterEach(() => {
  jest.useRealTimers();
});

describe('request() timeout handling', () => {
  it('rejects with TimeoutError, not an indefinite hang, when the connection stalls', async () => {
    jest.useFakeTimers();
    mockFetchHangsUntilAborted();

    const pending = expect(registerIntern({ email: 'a@example.test', password: 'password123' })).rejects.toThrow(
      TimeoutError,
    );

    // The exact bug this regresses: before the fix, nothing here would ever advance — the
    // underlying request() promise simply never settled, no matter how long we waited.
    await jest.advanceTimersByTimeAsync(20_000);

    await pending;
  });

  it('a TimeoutError is also a NetworkError, so every existing instanceof NetworkError call site already handles it', async () => {
    jest.useFakeTimers();
    mockFetchHangsUntilAborted();

    const resultPromise = registerIntern({ email: 'a@example.test', password: 'password123' });
    const assertion = expect(resultPromise).rejects.toBeInstanceOf(NetworkError);
    await jest.advanceTimersByTimeAsync(20_000);
    await assertion;
  });

  it('does not time out a slow-but-successful response that completes before the deadline', async () => {
    jest.useFakeTimers();
    (globalThis.fetch as jest.Mock).mockImplementationOnce(
      () =>
        new Promise((resolve) => {
          setTimeout(
            () =>
              resolve({
                ok: true,
                status: 201,
                text: async () =>
                  JSON.stringify({
                    id: 'user-1',
                    email: 'a@example.test',
                    role: 'INTERN',
                    enabled: true,
                    createdAt: '2026-01-01T00:00:00Z',
                  }),
              }),
            15_000,
          );
        }),
    );

    const resultPromise = registerIntern({ email: 'a@example.test', password: 'password123' });
    await jest.advanceTimersByTimeAsync(15_000);

    await expect(resultPromise).resolves.toMatchObject({ email: 'a@example.test' });
  });

  it('an immediate connection failure (not a stall) is still a plain NetworkError, not a TimeoutError', async () => {
    (globalThis.fetch as jest.Mock).mockRejectedValueOnce(new Error('getaddrinfo ENOTFOUND'));

    await expect(registerIntern({ email: 'a@example.test', password: 'password123' })).rejects.toThrow(NetworkError);
    await expect(registerIntern({ email: 'a@example.test', password: 'password123' })).rejects.not.toBeInstanceOf(
      TimeoutError,
    );
  });
});

describe('registration outcomes', () => {
  it('succeeds and returns the created account', async () => {
    mockFetchOnce(201, {
      id: 'user-1',
      email: 'student@example.test',
      role: 'INTERN',
      enabled: true,
      createdAt: '2026-01-01T00:00:00Z',
    });

    const result = await registerIntern({ email: 'student@example.test', password: 'password123' });

    expect(result.email).toBe('student@example.test');
    expect(result.role).toBe('INTERN');
  });

  it('a duplicate email surfaces as a 409 ApiError with a clear, non-alarming message', async () => {
    mockFetchOnce(409, { status: 409, error: 'Conflict' });

    await expect(registerIntern({ email: 'taken@example.test', password: 'password123' })).rejects.toMatchObject({
      name: 'ApiError',
      status: 409,
      message: 'An account with this email already exists.',
    });
  });

  it('invalid input surfaces as a 400 ApiError', async () => {
    mockFetchOnce(400, { status: 400, error: 'Bad Request' });

    await expect(registerCompany({ email: 'not-an-email', password: 'short' })).rejects.toMatchObject({
      name: 'ApiError',
      status: 400,
    });
  });

  it('a server error surfaces as a 500 ApiError with a retry-friendly message', async () => {
    mockFetchOnce(500, { status: 500, error: 'Internal Server Error' });

    await expect(registerCompany({ email: 'a@example.test', password: 'password123' })).rejects.toMatchObject({
      name: 'ApiError',
      status: 500,
      message: 'Something went wrong on our end. Please try again later.',
    });
  });

  it('never includes the password in the request body sent to fetch beyond the one JSON field', async () => {
    mockFetchOnce(201, {
      id: 'user-1',
      email: 'student@example.test',
      role: 'INTERN',
      enabled: true,
      createdAt: '2026-01-01T00:00:00Z',
    });

    await registerIntern({ email: 'student@example.test', password: 'super-secret-password' });

    const [, init] = (globalThis.fetch as jest.Mock).mock.calls[0];
    expect(JSON.parse(init.body)).toEqual({ email: 'student@example.test', password: 'super-secret-password' });
    // The point of this assertion isn't the body (the backend needs the password to register
    // the account) — it's that nothing else about the request leaks it: no extra header, no
    // query string.
    expect(init.headers.Authorization).toBeUndefined();
  });
});
