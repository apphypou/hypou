const memory = new Map<string, string>();

export function getWriteAttempt(key: string): string {
  const cached = memory.get(key);
  if (cached) return cached;
  const next = crypto.randomUUID();
  try {
    const saved = localStorage.getItem(key);
    if (saved) return saved;
    localStorage.setItem(key, next);
  } catch {
    memory.set(key, next);
  }
  return next;
}

export function clearWriteAttempt(key: string, requestId: string) {
  if (memory.get(key) === requestId) memory.delete(key);
  try {
    if (localStorage.getItem(key) === requestId) localStorage.removeItem(key);
  } catch {
    // The in-memory attempt was already cleared.
  }
}

async function changeDurableAttempt(key: string, change: (id: string | undefined, store: IDBObjectStore) => string | undefined) {
  const database = await new Promise<IDBDatabase>((resolve, reject) => {
    const request = indexedDB.open("hypou-write-attempts", 1);
    request.onupgradeneeded = () => request.result.createObjectStore("attempts");
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
  try {
    return await new Promise<string | undefined>((resolve, reject) => {
      const transaction = database.transaction("attempts", "readwrite", { durability: "strict" });
      const store = transaction.objectStore("attempts");
      const request = store.get(key);
      let id: string | undefined;
      request.onsuccess = () => { id = change(request.result, store); };
      transaction.oncomplete = () => resolve(id);
      transaction.onabort = () => reject(transaction.error);
    });
  } finally {
    database.close();
  }
}

export async function getDurableWriteAttempt(key: string): Promise<string> {
  if (typeof indexedDB === "undefined") return getWriteAttempt(key);
  const id = await changeDurableAttempt(key, (saved, store) => {
    if (saved) return saved;
    const next = getWriteAttempt(key);
    store.put(next, key);
    return next;
  });
  if (!id) throw new Error("Não foi possível registrar a tentativa de cadastro.");
  return id;
}

export async function moveDurableWriteAttempt(from: string, to: string, id: string) {
  const conflict = "Já existe outro cadastro pendente com estes dados.";
  if (typeof indexedDB === "undefined") {
    const target = localStorage.getItem(to);
    if (target && target !== id) throw new Error(conflict);
    localStorage.setItem(to, id);
  } else {
    const moved = await changeDurableAttempt(to, (saved, store) => {
      if (saved && saved !== id) return saved;
      store.put(id, to);
      const previous = store.get(from);
      previous.onsuccess = () => {
        if (previous.result === id) store.delete(from);
      };
      return id;
    });
    if (moved !== id) throw new Error(conflict);
  }
  clearWriteAttempt(from, id);
}

export async function clearDurableWriteAttempt(key: string, id: string) {
  clearWriteAttempt(key, id);
  if (typeof indexedDB !== "undefined") {
    await changeDurableAttempt(key, (saved, store) => {
      if (saved === id) store.delete(key);
      return undefined;
    });
  }
}

export async function readDurableWriteCheckpoint(key: string) {
  if (typeof indexedDB === "undefined") return localStorage.getItem(key) ?? undefined;
  return changeDurableAttempt(key, saved => saved);
}

export async function writeDurableWriteCheckpoint(key: string, value?: string) {
  if (typeof indexedDB === "undefined") {
    if (value === undefined) localStorage.removeItem(key);
    else localStorage.setItem(key, value);
    return;
  }
  await changeDurableAttempt(key, (_, store) => {
    if (value === undefined) store.delete(key);
    else store.put(value, key);
    return undefined;
  });
}

export async function updateDurableWriteCheckpoint(key: string, update: (saved?: string) => string) {
  if (typeof indexedDB === "undefined") throw new Error("Armazenamento persistente indisponível.");
  return changeDurableAttempt(key, (saved, store) => {
    const next = update(saved);
    if (next !== saved) store.put(next, key);
    return next;
  });
}
