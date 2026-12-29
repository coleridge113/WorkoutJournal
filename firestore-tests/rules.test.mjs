// Tests firestore.rules against the local emulator, over its REST API. No packages.
// Run from the project root (`command -v` because firebase puts its own older node first on PATH):
//   firebase emulators:exec --only firestore --project demo-workoutjournal "$(command -v node) --test firestore-tests/rules.test.mjs"
import assert from 'node:assert/strict';
import { beforeEach, describe, test } from 'node:test';

const host = process.env.FIRESTORE_EMULATOR_HOST;
const project = process.env.GCLOUD_PROJECT;
assert.ok(host && project?.startsWith('demo-'), 'Run through the emulator with a demo- project (see above)');

const root = `http://${host}/v1/projects/${project}/databases/(default)/documents`;

const base64 = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');

// The emulator accepts unsigned tokens.
function tokenFor(uid) {
  const now = Math.floor(Date.now() / 1000);
  const claims = { sub: uid, user_id: uid, aud: project, iss: `https://securetoken.google.com/${project}`, iat: now, exp: now + 3600 };
  return `${base64({ alg: 'none', typ: 'JWT' })}.${base64(claims)}.`;
}

const alice = tokenFor('alice');
const bob = tokenFor('bob');
const signedOut = null;
const admin = 'owner'; // The emulator's bypass of the rules, to seed and inspect.

function send(token, method, path, fields) {
  return fetch(`${root}/${path}`, {
    method,
    headers: token ? { Authorization: `Bearer ${token}` } : {},
    body: fields && JSON.stringify({ fields }),
  });
}

const document = (name, format) => ({
  name: { stringValue: name },
  ...(format !== undefined && { format: { integerValue: String(format) } }),
});

// A PATCH with no update mask replaces the whole document, as the app's send does.
// It is a create when the document doesn't exist and an update when it does.
const operations = {
  read: (token, path) => send(token, 'GET', path),
  create: (token, path) => send(token, 'PATCH', `${path}-new`, document('new', 5)),
  update: (token, path) => send(token, 'PATCH', path, document('changed', 5)),
  delete: (token, path) => send(token, 'DELETE', path),
};

async function expectStatus(response, status) {
  const answer = await response;
  assert.equal(answer.status, status, await answer.text());
}

async function seed(path, fields) {
  await expectStatus(send(admin, 'PATCH', path, fields), 200);
}

async function storedName(path) {
  const answer = await send(admin, 'GET', path);
  return (await answer.json()).fields?.name.stringValue;
}

const own = 'users/alice/exercises/one';

beforeEach(async () => {
  const cleared = await fetch(`http://${host}/emulator/v1/projects/${project}/databases/(default)/documents`, { method: 'DELETE' });
  assert.equal(cleared.status, 200);
});

describe('own documents', () => {
  for (const operation of ['read', 'create', 'delete']) {
    test(`can ${operation}`, async () => {
      await seed(own, document('stored', 5));
      await expectStatus(operations[operation](alice, own), 200);
    });
  }

  test('can list', async () => {
    await seed(own, document('stored', 5));
    await expectStatus(send(alice, 'GET', 'users/alice/exercises'), 200);
  });
});

for (const [who, token] of [['another user', bob], ['a signed-out caller', signedOut]]) {
  describe(who, () => {
    for (const [operation, run] of Object.entries(operations)) {
      test(`cannot ${operation}`, async () => {
        await seed(own, document('stored', 5));
        await expectStatus(run(token, own), 403);
        assert.equal(await storedName(own), 'stored');
        assert.equal(await storedName(`${own}-new`), undefined);
      });
    }

    test('cannot list', async () => {
      await seed(own, document('stored', 5));
      await expectStatus(send(token, 'GET', 'users/alice/exercises'), 403);
    });
  });
}

describe('update and the format', () => {
  const cases = [
    ['a lower format is refused', 5, 4, 403],
    ['the same format is allowed', 5, 5, 200],
    ['a higher format is allowed', 5, 6, 200],
    ['no format over a stored one is refused', 5, undefined, 403],
    ['a format over none is allowed', undefined, 5, 200],
    ['none over none is allowed', undefined, undefined, 200],
  ];
  for (const [name, stored, sent, status] of cases) {
    test(name, async () => {
      await seed(own, document('stored', stored));
      await expectStatus(send(alice, 'PATCH', own, document('changed', sent)), status);
      assert.equal(await storedName(own), status === 200 ? 'changed' : 'stored');
    });
  }
});

describe('outside users/', () => {
  const outside = 'exercises/one';
  for (const [operation, run] of Object.entries(operations)) {
    test(`a signed-in user cannot ${operation}`, async () => {
      await seed(outside, document('stored', 5));
      await expectStatus(run(alice, outside), 403);
      assert.equal(await storedName(outside), 'stored');
      assert.equal(await storedName(`${outside}-new`), undefined);
    });
  }
});
