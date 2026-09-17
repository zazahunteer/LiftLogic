// Tests of firestore.rules against the local Firestore emulator. Nothing here touches the real project,
// and no package has to be installed: Node 20 or newer has everything.
//
//   npx firebase-tools emulators:start --only firestore --project demo-liftlogic   (in one window)
//   node --test tools/rules-tests/rules.test.mjs                                  (in another)
//
// Every test checks both sides: the people who must be able to do something, and the people who must not.

import { test, before, beforeEach } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';

const HOST = process.env.FIRESTORE_EMULATOR_HOST ?? '127.0.0.1:8080';
const PROJECT = 'demo-rules';
const RULES = process.env.RULES_FILE ?? new URL('../../firestore.rules', import.meta.url);
const ROOT = `projects/${PROJECT}/databases/(default)/documents`;
const API = `http://${HOST}/v1/${ROOT}`;
const ADMIN = 'owner';

// ---------- A small client ----------

const part = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');

/** The emulator accepts tokens without a signature. The real server does not. */
function token(uid) {
  const now = Math.floor(Date.now() / 1000);
  return `${part({ alg: 'none', typ: 'JWT' })}.${part({
    iss: `https://securetoken.google.com/${PROJECT}`, aud: PROJECT, sub: uid, user_id: uid,
    iat: now, exp: now + 3600, auth_time: now, firebase: { sign_in_provider: 'password', identities: {} },
  })}.`;
}

function value(v) {
  if (v === null) return { nullValue: null };
  if (typeof v === 'boolean') return { booleanValue: v };
  if (typeof v === 'number') return Number.isInteger(v) ? { integerValue: String(v) } : { doubleValue: v };
  if (typeof v === 'string') return { stringValue: v };
  if (Array.isArray(v)) return { arrayValue: { values: v.map(value) } };
  return { mapValue: { fields: fields(v) } };
}
const fields = (o) => Object.fromEntries(Object.entries(o).map(([k, v]) => [k, value(v)]));

async function call(who, url, method = 'GET', body) {
  const headers = { 'Content-Type': 'application/json' };
  if (who) headers.Authorization = `Bearer ${who === ADMIN ? ADMIN : token(who)}`;
  const answer = await fetch(url, { method, headers, body: body && JSON.stringify(body) });
  const text = await answer.text();
  if (![200, 403, 404].includes(answer.status)) throw new Error(`${method} ${url}: ${answer.status} ${text}`);
  return { status: answer.status, json: text ? JSON.parse(text) : null };
}

const get = (who, path) => call(who, `${API}/${path}`);
const list = (who, path) => call(who, `${API}/${path}?pageSize=5`);
const write = (path, data) => ({ update: { name: `${ROOT}/${path}`, fields: fields(data) } });
const change = (path, data) => ({ ...write(path, data), updateMask: { fieldPaths: Object.keys(data) } });
const remove = (path) => ({ delete: `${ROOT}/${path}` });
const commit = (who, ...writes) => call(who, `${API}:commit`, 'POST', { writes });
const where = (who, collection, field, wanted) => call(who, `${API}:runQuery`, 'POST', {
  structuredQuery: {
    from: [{ collectionId: collection }],
    where: { fieldFilter: { field: { fieldPath: field }, op: 'EQUAL', value: value(wanted) } }, limit: 5,
  },
});

async function allowed(request, what) {
  assert.notEqual((await request).status, 403, `must be allowed: ${what}`);
}
async function refused(request, what) {
  assert.equal((await request).status, 403, `must be refused: ${what}`);
}

// ---------- Data ----------

const row = (uid, more = {}) => ({
  uid, name: 'Name', weekStart: 20808, weeklySets: 12, weeklyVolume: 4200.5, updatedAt: 1798000000000, ...more,
});
const group = (id, code, ownerId, more = {}) => ({ id, name: 'Friends', code, ownerId, createdAt: 1798000000000, ...more });

before(async () => {
  const answer = await fetch(`http://${HOST}/emulator/v1/projects/${PROJECT}:securityRules`, {
    method: 'PUT', headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ rules: { files: [{ name: 'firestore.rules', content: readFileSync(RULES, 'utf8') }] } }),
  });
  assert.equal(answer.status, 200, await answer.text());
});

/** Group g1 is a new one. Group old was made by an earlier version: no code document, no code in the rows. */
beforeEach(async () => {
  await fetch(`http://${HOST}/emulator/v1/projects/${PROJECT}/databases/(default)/documents`, { method: 'DELETE' });
  await commit(ADMIN,
    write('groups/g1', group('g1', 'AAAAAA', 'olga')), write('groupCodes/AAAAAA', { groupId: 'g1' }),
    write('groups/g1/members/olga', row('olga', { joinCode: 'AAAAAA' })),
    write('groups/g1/members/max', row('max', { joinCode: 'AAAAAA' })),
    write('groups/old', group('old', 'BBBBBB', 'olga')),
    write('groups/old/members/olga', row('olga')), write('groups/old/members/max', row('max')),
    write('users/max', { uid: 'max', name: 'Max', units: 'KG' }),
    write('users/max/workouts/w1', { dateMillis: 1798000000000, sets: [], finished: false }),
    write('users/max/days/20800', { epochDay: 20800, nutrition: null }),
    write('config/ai', { model: 'x' }));
});

// ---------- The account ----------

test('an account belongs to its owner alone', async () => {
  for (const path of ['users/max', 'users/max/workouts/w1', 'users/max/days/20800']) {
    await allowed(get('max', path), `max reads ${path}`);
    await refused(get('stranger', path), `stranger reads ${path}`);
    await refused(get(null, path), `nobody reads ${path}`);
    await refused(commit('stranger', remove(path)), `stranger deletes ${path}`);
  }
  await refused(list('stranger', 'users'), 'list of the users');
  await refused(list('stranger', 'users/max/workouts'), 'list of the workouts of another user');
  await refused(commit('stranger', change('users/max', { name: 'X' })), 'stranger renames max');
});

test('the owner writes every kind of document the app has', async () => {
  await allowed(commit('new', write('users/new', { uid: 'new', name: 'New', plan: [], goal: 'HYPERTROPHY' })), 'profile');
  await allowed(commit('max', change('users/max', { units: 'LB' })), 'one field of the profile');
  await allowed(commit('max', write('users/max/workouts/w2', { dateMillis: 1, sets: [{ reps: 5 }], finished: true })), 'workout');
  await allowed(commit('max', change('users/max/days/20800', { manualSleepMinutes: 400 })), 'one field of a day');
  await allowed(commit('max', write('users/max/days/20801', { epochDay: 20801, zoneId: 'UTC' })), 'new day');
  await allowed(commit('max', write('users/max/gyms/x', { id: 'x', name: 'Gym' })), 'gym');
  await allowed(commit('max', write('users/max/plans/3', { revision: 3, plan: [] })), 'older plan');
  await allowed(commit('max', write('users/max/measurements/m', { value: 80.5 })), 'measurement');
  await allowed(commit('max', write('users/max/strengthRecords/r', { id: 'r', exerciseId: 'squat' })), 'record');
  for (const path of ['workouts/w1', 'days/20800', 'gyms/x', 'plans/3']) {
    await allowed(commit('max', remove(`users/max/${path}`)), `deletes ${path}`);
  }
  await allowed(commit('max', remove('users/max')), 'deletes the profile');
});

test('documents of old versions can still be changed', async () => {
  await commit(ADMIN, write('users/old1', { name: null }), write('users/old1/workouts/w', { dateMillis: 5.0 }),
    write('users/old1/days/7', { epochDay: 7, checkIn: null }));
  await allowed(commit('old1', change('users/old1', { units: 'KG' })), 'profile without uid');
  await allowed(commit('old1', change('users/old1/workouts/w', { finished: true })), 'workout without sets');
  await allowed(commit('old1', change('users/old1/days/7', { weightKg: 80 })), 'day');
});

test('broken values do not get into the account', async () => {
  await refused(commit('max', change('users/max', { uid: 'olga' })), 'the uid of someone else');
  await refused(commit('max', change('users/max', { name: 'x'.repeat(500) })), 'a very long name');
  await refused(commit('max', change('users/max', { plan: 'text' })), 'a plan that is not a list');
  await refused(commit('max', change('users/max/workouts/w1', { dateMillis: 'today' })), 'a date that is text');
  await refused(commit('max', change('users/max/workouts/w1', { sets: 'many' })), 'sets that are not a list');
  await refused(commit('max', write('users/max/days/20802', { epochDay: 5 })), 'a day under the number of another day');
  await refused(commit('max', write('users/max/anything/x', { a: 1 })), 'a collection the app does not have');
});

test('the settings of the app are read only', async () => {
  await allowed(get('max', 'config/ai'), 'reads');
  await refused(get(null, 'config/ai'), 'nobody reads');
  await refused(commit('max', change('config/ai', { model: 'y' })), 'writes');
});

// ---------- Groups ----------

for (const id of ['g1', 'old']) {
  test(`group ${id}: only members see it`, async () => {
    for (const member of ['olga', 'max']) {
      await allowed(get(member, `groups/${id}`), `${member} reads the group`);
      await allowed(list(member, `groups/${id}/members`), `${member} reads the table`);
    }
    for (const who of ['stranger', null]) {
      await refused(get(who, `groups/${id}`), `${who} reads the group`);
      await refused(get(who, `groups/${id}/members/max`), `${who} reads a row`);
      await refused(list(who, `groups/${id}/members`), `${who} reads the table`);
    }
  });

  test(`group ${id}: a member writes only the own row`, async () => {
    await allowed(commit('max', write(`groups/${id}/members/max`, row('max', { weeklySets: 20 }))), 'own row, as old versions write it');
    await refused(commit('max', write(`groups/${id}/members/olga`, row('olga', { weeklySets: 0 }))), 'the row of another member');
    await refused(commit('max', remove(`groups/${id}/members/olga`)), 'removes another member');
    await refused(commit('max', write(`groups/${id}/members/max`, row('olga'))), 'pretends to be another member');
    await refused(commit('max', change(`groups/${id}`, { name: 'X' })), 'renames the group');
    await refused(commit('max', remove(`groups/${id}`)), 'deletes the group');
    await allowed(commit('max', remove(`groups/${id}/members/max`)), 'leaves');
    await refused(get('max', `groups/${id}`), 'reads after leaving');
  });
}

test('nobody can list the groups or the codes', async () => {
  for (const who of ['stranger', 'max', null]) {
    await refused(list(who, 'groups'), `${who} lists the groups`);
    await refused(list(who, 'groupCodes'), `${who} lists the codes`);
    await refused(where(who, 'groups', 'code', 'AAAAAA'), `${who} searches a group by its code`);
  }
});

test('joining needs the code', async () => {
  await refused(get(null, 'groupCodes/AAAAAA'), 'nobody looks up a code');
  await allowed(get('kim', 'groupCodes/AAAAAA'), 'looks up the code');
  assert.equal((await get('kim', 'groupCodes/ZZZZZZ')).status, 404, 'a wrong code is not found');
  await refused(commit('kim', write('groups/g1/members/kim', row('kim'))), 'without a code');
  await refused(commit('kim', write('groups/g1/members/kim', row('kim', { joinCode: 'BBBBBB' }))), 'with a wrong code');
  await refused(commit('kim', write('groups/none/members/kim', row('kim', { joinCode: 'AAAAAA' }))), 'a group that does not exist');
  await allowed(commit('kim', write('groups/g1/members/kim', row('kim', { joinCode: 'AAAAAA' }))), 'with the code');
  await allowed(get('kim', 'groups/g1'), 'reads after joining');
});

test('a new group is made in one step', async () => {
  const make = (uid, id, code, more = {}) => commit(uid,
    write(`groups/${id}`, group(id, code, uid, more)), write(`groupCodes/${code}`, { groupId: id }),
    write(`groups/${id}/members/${uid}`, row(uid, { joinCode: code })));
  await allowed(make('kim', 'g2', 'CCCCCC'), 'new group');
  await allowed(get('kim', 'groups/g2'), 'the owner reads it');
  await refused(make('kim', 'g3', 'AAAAAA'), 'a code that is taken');
  await refused(make('kim', 'g4', 'DDDDDD', { ownerId: 'olga' }), 'a group in the name of another user');
  await refused(make('kim', 'g5', 'abc'), 'a code of another form');
  await refused(make('kim', 'g6', 'EEEEEE', { name: '' }), 'no name');
  await allowed(commit('leo', write('groups/g7', group('g7', 'FFFFFF', 'leo'))), 'an old version makes a group');
  await allowed(commit('leo', write('groups/g7/members/leo', row('leo'))), 'and then its own row');
});

test('a code can not be taken over', async () => {
  await refused(commit('stranger', write('groupCodes/AAAAAA', { groupId: 'g9' })), 'points a code to another group');
  await refused(commit('stranger', write('groupCodes/BBBBBB', { groupId: 'old' })), 'a stranger adds the code of an old group');
  await refused(commit('max', write('groupCodes/GGGGGG', { groupId: 'old' })), 'a member invents a code');
  await refused(commit('max', remove('groupCodes/AAAAAA')), 'a member deletes the code');
  await allowed(commit('max', write('groupCodes/BBBBBB', { groupId: 'old' })), 'a member adds the code of an old group');
  await allowed(commit('kim', write('groups/old/members/kim', row('kim', { joinCode: 'BBBBBB' }))), 'then people join it');
});

test('the owner deletes the group with everything in it', async () => {
  for (const [id, code] of [['g1', 'AAAAAA'], ['old', 'BBBBBB']]) {
    await allowed(commit('olga', remove(`groups/${id}/members/max`), remove(`groups/${id}/members/olga`),
      remove(`groupCodes/${code}`), remove(`groups/${id}`)), `deletes ${id}`);
    assert.equal((await get('max', `groups/${id}`)).status, 404, 'a former member learns that it is gone');
    assert.equal((await get(ADMIN, `groupCodes/${code}`)).status, 404);
  }
  await allowed(where('olga', 'groups', 'ownerId', 'olga'), 'the owner finds the own groups');
  await refused(where('max', 'groups', 'ownerId', 'olga'), 'another user finds them');
});

test('a row holds only sensible numbers', async () => {
  const put = (more) => commit('max', write('groups/g1/members/max', row('max', { joinCode: 'AAAAAA', ...more })));
  await refused(put({ weeklySets: -1 }), 'negative sets');
  await refused(put({ weeklySets: 'many' }), 'sets as text');
  await refused(put({ weeklyVolume: 1e12 }), 'a volume nobody can lift');
  await refused(put({ name: 'x'.repeat(500) }), 'a very long name');
  await refused(put({ link: 'http://x' }), 'a field the app does not have');
  await allowed(put({ weeklySets: 0, weeklyVolume: 0, name: null }), 'an empty week');
  await allowed(put({ plannedWorkouts: 4, doneWorkouts: 3, planPercent: 72 }), 'the numbers of the plan');
  await refused(put({ plannedWorkouts: 4, doneWorkouts: 3, planPercent: 101 }), 'more than the whole plan');
  await refused(put({ plannedWorkouts: 4, doneWorkouts: -3, planPercent: 0 }), 'negative workouts');
  await refused(put({ plannedWorkouts: 'four' }), 'workouts as text');
});
