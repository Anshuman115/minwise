/** The AI key lives in IndexedDB: unlike chrome.storage, web page processes cannot read it through a content script. */

function open(): Promise<IDBDatabase> {
  const { promise, resolve, reject } = Promise.withResolvers<IDBDatabase>();
  const request = indexedDB.open('minwise', 1);
  request.onupgradeneeded = () => request.result.createObjectStore('secret');
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error);
  return promise;
}

async function run<T>(mode: IDBTransactionMode, act: (store: IDBObjectStore) => IDBRequest<T>): Promise<T> {
  const db = await open();
  const { promise, resolve, reject } = Promise.withResolvers<T>();
  const request = act(db.transaction('secret', mode).objectStore('secret'));
  request.onsuccess = () => resolve(request.result);
  request.onerror = () => reject(request.error);
  return promise.finally(() => db.close());
}

export const readKey = async (): Promise<string> => (await run<string | undefined>('readonly', s => s.get('ai'))) ?? '';
export const writeKey = async (key: string): Promise<void> => void (await run('readwrite', s => s.put(key, 'ai')));
