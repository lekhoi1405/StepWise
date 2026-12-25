const assert = require("node:assert/strict");
const { test } = require("node:test");

// Chỉ gọi Auth Emulator ở loopback với project demo; không gửi yêu cầu tới Firebase thật.
const api = "http://127.0.0.1:9099/identitytoolkit.googleapis.com/v1";
const key = "demo-key";
const project = "demo-stepwise";
async function post(method, body) {
    const response = await fetch(`${api}/${method}?key=${key}`, {
        method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify(body),
    });
    return { status: response.status, body: await response.json() };
}

test("email registration, verification, sign-in and reset stay in emulator", async () => {
    const email = `fixture-${Date.now()}@example.test`;
    const password = "Fixture-password-123";
    const created = await post("accounts:signUp", { email, password, returnSecureToken: true });
    assert.equal(created.status, 200);
    const duplicate = await post("accounts:signUp", { email, password, returnSecureToken: true });
    assert.notEqual(duplicate.status, 200);
    const initial = await post("accounts:lookup", { idToken: created.body.idToken });
    assert.equal(initial.body.users[0].emailVerified, false);
    assert.equal((await post("accounts:sendOobCode", { requestType: "VERIFY_EMAIL", idToken: created.body.idToken })).status, 200);
    const messages = await (await fetch(`http://127.0.0.1:9099/emulator/v1/projects/${project}/oobCodes`)).json();
    const verification = messages.oobCodes.find(x => x.email === email && x.requestType === "VERIFY_EMAIL");
    assert.ok(verification && verification.oobCode);
    assert.equal((await post("accounts:update", { oobCode: verification.oobCode })).status, 200);
    const signedIn = await post("accounts:signInWithPassword", { email, password, returnSecureToken: true });
    assert.equal(signedIn.status, 200);
    const verified = await post("accounts:lookup", { idToken: signedIn.body.idToken });
    assert.equal(verified.body.users[0].emailVerified, true);
    assert.notEqual((await post("accounts:signInWithPassword", {
        email, password: "wrong-password", returnSecureToken: true,
    })).status, 200);
    assert.equal((await post("accounts:sendOobCode", { requestType: "PASSWORD_RESET", email })).status, 200);
});
