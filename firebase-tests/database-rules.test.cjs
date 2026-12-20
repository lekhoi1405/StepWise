const assert = require("node:assert/strict");
const { after, before, test } = require("node:test");
const {
    assertFails,
    assertSucceeds,
    initializeTestEnvironment,
} = require("@firebase/rules-unit-testing");

const projectId = "demo-stepwise";
const databaseUrl = "https://demo-stepwise-default-rtdb.firebaseio.com";
const firstProfile = "users/test-a/profile";
const secondProfile = "users/test-b/profile";
let environment;
let accountA;
let accountB;
let signedOut;

before(async () => {
    environment = await initializeTestEnvironment({
        projectId,
        database: { host: "127.0.0.1", port: 9000 },
    });
    accountA = environment.authenticatedContext("test-a").database(databaseUrl);
    accountB = environment.authenticatedContext("test-b").database(databaseUrl);
    signedOut = environment.unauthenticatedContext().database(databaseUrl);
});

after(async () => {
    await environment?.cleanup();
});

test("each owner can write and read their own profile", async () => {
    await assertSucceeds(accountA.ref(firstProfile).set({ displayName: "Fixture A" }));
    await assertSucceeds(accountB.ref(secondProfile).set({ displayName: "Fixture B" }));

    const profileA = await assertSucceeds(accountA.ref(firstProfile).once("value"));
    const profileB = await assertSucceeds(accountB.ref(secondProfile).once("value"));
    assert.equal(profileA.val().displayName, "Fixture A");
    assert.equal(profileB.val().displayName, "Fixture B");
});

test("cross-account reads and writes are denied in both directions", async () => {
    await assertFails(accountB.ref(firstProfile).once("value"));
    await assertFails(accountB.ref(firstProfile).update({ displayName: "Changed" }));
    await assertFails(accountA.ref(secondProfile).once("value"));
    await assertFails(accountA.ref(secondProfile).update({ displayName: "Changed" }));
    await assertFails(accountB.ref().update({
        "users/test-b/profile/displayName": "Allowed on its own",
        "users/test-a/profile/displayName": "Cross-account write",
    }));
});

test("reads and writes without authentication are denied", async () => {
    await assertFails(signedOut.ref(firstProfile).once("value"));
    await assertFails(signedOut.ref(firstProfile).set({ displayName: "Changed" }));
});

test("authenticated clients cannot list all users or access unrelated paths", async () => {
    await assertFails(accountA.ref("users").once("value"));
    await assertFails(accountA.ref("users").set({ "test-a": { profile: {} } }));
    await assertFails(accountA.ref("outside-users").once("value"));
    await assertFails(accountA.ref("outside-users").set(true));
});
