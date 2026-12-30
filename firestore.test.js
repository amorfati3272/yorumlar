const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = process.env.GCP_PROJECT || "gen-lang-client-0355693813";
const DATABASE_ID = "ai-studio-android-yorumlar-00be6355-2f39-4724-8312-96d66d7258a5";
const [EMULATOR_HOST, EMULATOR_PORT_STR] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const EMULATOR_PORT = parseInt(EMULATOR_PORT_STR, 10);

let testEnv;

function validComment(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    siteId: "letterboxd",
    sourceName: "Letterboxd",
    sourceDomain: "letterboxd.com",
    sourceGroup: "COMMUNITY",
    contributorUid: uid,
    visibility: "shared",
    mediaKey: "tt15239678",
    mediaTitle: "Dune: Part Two",
    imdbId: "tt15239678",
    episodeLabel: "Film",
    commentUrl: "https://letterboxd.com/film/dune-part-two/reviews/",
    bodyText: "Astonishing cinematography and sound design.",
    rawUsername: "cinephile",
    rawDateText: "2025-02-10",
    commentTimestampMs: 1739145600000,
    likesCount: 42,
    repliesCount: 3,
    userRating: 9.0,
    spoilerFlag: false,
    sentimentLabel: "POSITIVE",
    moodTag: "Epic",
    siteSpecificFields: { ratingText: "★★★★½", rewatch: "true" },
    createdAt: ts,
    updatedAt: ts,
    ...overrides
  };
}

function validSiteConfig(uid, siteId = "yabancidizi", overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    siteId,
    name: "YabancıDizi",
    sourceGroup: "STREAMING",
    categories: ["Dizi"],
    activeDomain: "yabancidizi.tv",
    candidateDomains: ["yabancidizi.tv", "yabancidizi.pro"],
    protectionType: "CLOUDFLARE",
    defaultEnabled: true,
    fetchMode: "STATIC_HTML",
    searchMethod: "GET",
    searchPathTemplate: "/arama?q={query}",
    searchFormParam: "q",
    resultLinkSelector: "a[href*='/dizi/']",
    episodeLinkSelector: "a[href*='sezon']",
    clickBeforeParseSelector: "",
    ajaxUrlTemplate: "",
    ajaxPostIdRegex: "",
    commentItemSelector: ".comment-item",
    authorSelector: ".comment-author",
    bodySelector: ".comment-text",
    dateSelector: ".comment-date",
    dateAttr: "",
    likesSelector: ".like-count",
    likesAttr: "",
    ratingSelector: "",
    spoilerSelector: ".spoiler",
    nextPageSelector: "a.next",
    stripSelectors: [".comment-reply", ".reply-form"],
    minCommentLength: 12,
    configVersion: 1,
    notes: "Streaming rule",
    contributorUid: uid,
    visibility: "public",
    createdAt: ts,
    updatedAt: ts,
    ...overrides
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules: fs.readFileSync("firestore.rules", "utf8"),
      host: EMULATOR_HOST,
      port: EMULATOR_PORT
    }
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

test("denies all unauthenticated reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  await assertFails(unauthDb.collection("site_comments/letterboxd/entries").doc("entry12345").get());
  await assertFails(unauthDb.collection("site_comments/letterboxd/entries").doc("entry12345").set(validComment("alice")));
  await assertFails(unauthDb.collection("users").doc("alice").get());
  await assertFails(unauthDb.collection("site_configs").doc("yabancidizi").get());
  await assertFails(unauthDb.collection("site_configs").where("visibility", "==", "public").get());
  await assertFails(unauthDb.collection("site_configs").doc("yabancidizi").set(validSiteConfig("alice")));
});

test("allows owner-only user profile access", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc("alice").set({
      userId: "alice",
      displayName: "Alice",
      contributorHandle: "alice",
      totalSharedCount: 0,
      createdAt: ts,
      updatedAt: ts
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc("alice").get());
  await assertFails(bobDb.collection("users").doc("alice").get());
  await assertFails(
    bobDb.collection("users").doc("alice").update({ displayName: "Hacked", updatedAt: new Date(Date.now() - 1000) })
  );
});

test("allows checking non-existent comment entry, creating shared entry, and filtered listing", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);
  const ref = aliceDb.collection("site_comments/letterboxd/entries").doc("lb_entry_01");

  await assertSucceeds(ref.get());
  await assertSucceeds(ref.set(validComment("alice")));

  await assertSucceeds(bobDb.collection("site_comments/letterboxd/entries").doc("lb_entry_01").get());
  await assertSucceeds(
    bobDb.collection("site_comments/letterboxd/entries")
      .where("visibility", "==", "shared")
      .where("mediaKey", "==", "tt15239678")
      .get()
  );

  await assertFails(bobDb.collection("site_comments/letterboxd/entries").get());
});

test("blocks cross-user comment updates/deletes, extra keys, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);
  const ref = aliceDb.collection("site_comments/letterboxd/entries").doc("lb_entry_02");

  await assertSucceeds(ref.set(validComment("alice")));
  await assertFails(
    bobDb.collection("site_comments/letterboxd/entries").doc("lb_entry_02").update({
      bodyText: "Tampered",
      updatedAt: new Date(Date.now() - 1000)
    })
  );
  await assertFails(bobDb.collection("site_comments/letterboxd/entries").doc("lb_entry_02").delete());

  await assertFails(
    aliceDb.collection("site_comments/letterboxd/entries").doc("lb_entry_03")
      .set(validComment("alice", { email: "leak@example.com" }))
  );

  const futureDate = new Date(Date.now() + 86_400_000);
  await assertFails(
    aliceDb.collection("site_comments/letterboxd/entries").doc("lb_entry_04")
      .set(validComment("alice", { createdAt: futureDate, updatedAt: futureDate }))
  );
});

test("allows signed-in public site_configs read/query, owner update, and rejects tampering/unfiltered list", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);
  const ref = aliceDb.collection("site_configs").doc("yabancidizi");

  // Existence check + create
  await assertSucceeds(ref.get());
  await assertSucceeds(ref.set(validSiteConfig("alice", "yabancidizi")));

  // Signed-in peer can read & list with visibility == public filter
  await assertSucceeds(bobDb.collection("site_configs").doc("yabancidizi").get());
  await assertSucceeds(bobDb.collection("site_configs").where("visibility", "==", "public").limit(150).get());

  // Unfiltered query denied
  await assertFails(bobDb.collection("site_configs").get());

  // Owner can update activeDomain and updatedAt
  await assertSucceeds(
    ref.update({
      activeDomain: "yabancidizi.pro",
      configVersion: 2,
      updatedAt: new Date(Date.now() - 500)
    })
  );

  // Cross-user update or delete denied
  await assertFails(
    bobDb.collection("site_configs").doc("yabancidizi").update({
      activeDomain: "evil.com",
      updatedAt: new Date(Date.now() - 500)
    })
  );
  await assertFails(bobDb.collection("site_configs").doc("yabancidizi").delete());

  // Extra ghost field & future timestamp denied
  await assertFails(
    aliceDb.collection("site_configs").doc("dizibox")
      .set(validSiteConfig("alice", "dizibox", { extraField: true }))
  );
  const futureDate = new Date(Date.now() + 86_400_000);
  await assertFails(
    aliceDb.collection("site_configs").doc("dizilla")
      .set(validSiteConfig("alice", "dizilla", { createdAt: futureDate, updatedAt: futureDate }))
  );
});
