import { test, before, after, beforeEach } from "node:test";
import fs from "node:fs";
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds
} from "@firebase/rules-unit-testing";
import {
  doc,
  getDoc,
  setDoc,
  updateDoc,
  deleteDoc,
  collection,
  query,
  where,
  getDocs,
  serverTimestamp,
  Timestamp
} from "firebase/firestore";

const PROJECT_ID = "gen-lang-client-0355693813";
const DATABASE_ID = "ai-studio-android-yorumlar-00be6355-2f39-4724-8312-96d66d7258a5";

let testEnv;

function validComment(uid, overrides = {}) {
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
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
    ...overrides
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      databaseId: DATABASE_ID,
      rules: fs.readFileSync("firestore.rules", "utf8"),
      host: "127.0.0.1",
      port: 8085
    }
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  await testEnv.cleanup();
});

test("denies all unauthenticated reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore(DATABASE_ID);
  await assertFails(getDoc(doc(unauthDb, "site_comments/letterboxd/entries/entry12345")));
  await assertFails(setDoc(doc(unauthDb, "site_comments/letterboxd/entries/entry12345"), validComment("alice")));
  await assertFails(getDoc(doc(unauthDb, "users/alice")));
});

test("allows owner-only user profile access", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);

  await assertSucceeds(
    setDoc(doc(aliceDb, "users/alice"), {
      userId: "alice",
      displayName: "Alice",
      contributorHandle: "alice",
      totalSharedCount: 0,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp()
    })
  );
  await assertSucceeds(getDoc(doc(aliceDb, "users/alice")));
  await assertFails(getDoc(doc(bobDb, "users/alice")));
  await assertFails(
    updateDoc(doc(bobDb, "users/alice"), { displayName: "Hacked", updatedAt: serverTimestamp() })
  );
});

test("allows checking non-existent entry, creating shared entry, and filtered listing", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);
  const ref = doc(aliceDb, "site_comments/letterboxd/entries/lb_entry_01");

  // Existence check before create (resource == null)
  await assertSucceeds(getDoc(ref));
  await assertSucceeds(setDoc(ref, validComment("alice")));

  // Bob can read shared comment via get and filtered query
  await assertSucceeds(getDoc(doc(bobDb, "site_comments/letterboxd/entries/lb_entry_01")));
  const sharedQuery = query(
    collection(bobDb, "site_comments/letterboxd/entries"),
    where("visibility", "==", "shared"),
    where("mediaKey", "==", "tt15239678")
  );
  await assertSucceeds(getDocs(sharedQuery));

  // Unfiltered list query is rejected by rules
  await assertFails(getDocs(collection(bobDb, "site_comments/letterboxd/entries")));
});

test("blocks cross-user updates/deletes, extra keys, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore(DATABASE_ID);
  const bobDb = testEnv.authenticatedContext("bob").firestore(DATABASE_ID);
  const ref = doc(aliceDb, "site_comments/letterboxd/entries/lb_entry_02");

  await assertSucceeds(setDoc(ref, validComment("alice")));
  await assertFails(
    updateDoc(doc(bobDb, "site_comments/letterboxd/entries/lb_entry_02"), {
      bodyText: "Tampered",
      updatedAt: serverTimestamp()
    })
  );
  await assertFails(deleteDoc(doc(bobDb, "site_comments/letterboxd/entries/lb_entry_02")));

  // Extra undeclared field denied
  await assertFails(
    setDoc(
      doc(aliceDb, "site_comments/letterboxd/entries/lb_entry_03"),
      validComment("alice", { email: "leak@example.com" })
    )
  );

  // Future timestamp denied
  const futureDate = Timestamp.fromMillis(Date.now() + 86_400_000);
  await assertFails(
    setDoc(
      doc(aliceDb, "site_comments/letterboxd/entries/lb_entry_04"),
      validComment("alice", { createdAt: futureDate, updatedAt: futureDate })
    )
  );
});
