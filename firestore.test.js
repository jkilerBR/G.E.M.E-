const { test, before, after, beforeEach } = require('node:test');
const fs = require('node:fs');
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} = require('@firebase/rules-unit-testing');

const PROJECT_ID = 'gen-lang-client-0266966023';
const DATABASE_ID = 'ai-studio-android-iadastre-f9d0620b-2574-4d14-8439-e81e94b58d70';
const RULES = fs.readFileSync('firestore.rules', 'utf8');

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: RULES,
      host: '127.0.0.1',
      port: 8085
    }
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

const validCommand = (userId, overrides = {}) => {
  const pastTs = new Date(Date.now() - 1000);
  return {
    userId,
    userText: 'Que horas são?',
    aiText: 'São 20:00 no seu pequeno planeta.',
    timestampMs: 1767060000000,
    modality: 'VOICE',
    skillCode: 'SK-CLK',
    skillLabel: 'Horário',
    createdAt: pastTs,
    updatedAt: pastTs,
    ...overrides
  };
};

const validPersona = (userId, overrides = {}) => ({
  userId,
  sarcasmLevel: 'SHARP',
  archetype: 'GOTHIC',
  autoSpeak: true,
  voicePitch: 0.8,
  voiceRate: 0.98,
  updatedAt: new Date(Date.now() - 1000),
  ...overrides
});

test('unauthenticated users are denied read and write everywhere', async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection('users').doc('alice').collection('commands').doc('c_1').get());
  await assertFails(unauth.collection('users').doc('alice').collection('commands').doc('c_1').set(validCommand('alice')));
  await assertFails(unauth.collection('users').doc('alice').collection('settings').doc('persona').get());
  await assertFails(unauth.collection('users').doc('alice').collection('settings').doc('persona').set(validPersona('alice')));
});

test('owner can create, read, update, and delete own command records', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const ref = aliceDb.collection('users').doc('alice').collection('commands').doc('c_1767060000000_abcd1234');
  const created = validCommand('alice');

  await assertSucceeds(ref.set(created));
  await assertSucceeds(ref.get());
  await assertSucceeds(ref.update({
    aiText: 'Resposta atualizada pela IA das Trevas.',
    updatedAt: new Date(Date.now() - 500)
  }));
  await assertSucceeds(ref.delete());
});

test('users cannot access or overwrite another user commands or persona', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const bobDb = testEnv.authenticatedContext('bob').firestore();

  const aliceCmd = aliceDb.collection('users').doc('alice').collection('commands').doc('c_1');
  const alicePersona = aliceDb.collection('users').doc('alice').collection('settings').doc('persona');
  await assertSucceeds(aliceCmd.set(validCommand('alice')));
  await assertSucceeds(alicePersona.set(validPersona('alice')));

  await assertFails(bobDb.collection('users').doc('alice').collection('commands').doc('c_1').get());
  await assertFails(bobDb.collection('users').doc('alice').collection('commands').doc('c_1').delete());
  await assertFails(bobDb.collection('users').doc('alice').collection('commands').doc('c_2').set(validCommand('alice')));
  await assertFails(bobDb.collection('users').doc('alice').collection('settings').doc('persona').get());
  await assertFails(bobDb.collection('users').doc('alice').collection('settings').doc('persona').set(validPersona('bob')));
});

test('command record validation rejects extra fields, invalid modality, and immutable field mutation', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const col = aliceDb.collection('users').doc('alice').collection('commands');

  await assertFails(col.doc('c_extra').set(validCommand('alice', { hacked: true })));
  await assertFails(col.doc('c_mod').set(validCommand('alice', { modality: 'TELEPATHY' })));
  await assertFails(col.doc('c_uid').set(validCommand('bob')));
  await assertFails(col.doc('bad id!').set(validCommand('alice')));
  await assertFails(col.doc('c_future').set(validCommand('alice', { createdAt: new Date(Date.now() + 600000) })));

  // Valid without optional skillCode/skillLabel
  const minimal = validCommand('alice');
  delete minimal.skillCode;
  delete minimal.skillLabel;
  await assertSucceeds(col.doc('c_min').set(minimal));

  // Immutable createdAt and userId cannot change on update
  await assertFails(col.doc('c_min').update({
    createdAt: new Date(Date.now() - 5000),
    updatedAt: new Date(Date.now() - 100)
  }));
  await assertFails(col.doc('c_min').update({
    userId: 'bob',
    updatedAt: new Date(Date.now() - 100)
  }));
});

test('persona config validation enforces enum values and voice slider ranges', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  const ref = aliceDb.collection('users').doc('alice').collection('settings').doc('persona');

  await assertSucceeds(ref.set(validPersona('alice')));
  await assertSucceeds(ref.update({
    sarcasmLevel: 'SUPREME',
    archetype: 'EXECUTIVE',
    autoSpeak: false,
    voicePitch: 1.25,
    voiceRate: 1.3,
    updatedAt: new Date(Date.now() - 500)
  }));

  await assertFails(ref.update({ sarcasmLevel: 'EXTREME', updatedAt: new Date(Date.now() - 200) }));
  await assertFails(ref.update({ archetype: 'PIRATE', updatedAt: new Date(Date.now() - 200) }));
  await assertFails(ref.update({ voicePitch: 2.5, updatedAt: new Date(Date.now() - 200) }));
  await assertFails(ref.update({ voiceRate: 0.2, updatedAt: new Date(Date.now() - 200) }));
  await assertFails(ref.set(validPersona('alice', { extra: 'nope' })));
});

test('unknown collections are denied by default', async () => {
  const aliceDb = testEnv.authenticatedContext('alice').firestore();
  await assertFails(aliceDb.collection('secrets').doc('doc1').set({ foo: 'bar' }));
  await assertFails(aliceDb.collection('secrets').doc('doc1').get());
});
