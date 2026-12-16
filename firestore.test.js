const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";
const LEGACY_EMAIL = "kkkbkbjbgvvhbh@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection and removed admin collections stay locked", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("sham_chats").doc("c1").get());
  await assertFails(unauthDb.collection("sham_statuses").doc("s1").get());
  await assertFails(unauthDb.collection("phone_lookup").doc("abc").get());
  await assertFails(unauthDb.collection("reports").doc("r1").get());
  await assertFails(unauthDb.collection("support_tickets").doc("t1").get());

  // Even a signed-in user matching the legacy email cannot access removed admin/ban/announcement paths or another user's profile
  const legacyEmailDb = testEnv.authenticatedContext("other_uid_999", {
    email: LEGACY_EMAIL,
    email_verified: true,
  }).firestore();
  await assertFails(legacyEmailDb.collection("admins").doc("a1").set({ role: "admin" }));
  await assertFails(legacyEmailDb.collection("banned_users").doc(ALICE_UID).set({ targetUid: ALICE_UID }));
  await assertFails(legacyEmailDb.collection("app_announcements").doc("ann1").set({ title: "x" }));
  await assertFails(legacyEmailDb.collection("users").doc(ALICE_UID).get());
});

test("Authenticated owner manages profile, unverified display phone, contacts, synced_contacts while PII/forging fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);
  const fakePhoneHash = "a".repeat(64);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      email: "ahmad@example.com",
      phoneCountryCode: "+963",
      phoneNumber: "+963991234567",
      phoneVerified: false,
      hideNotificationPreview: false,
      fontFamilyKey: "THULUTH",
      fontScale: 1.0,
      fontWeightLevel: 400,
      preferredModel: "SHAM",
      merchantModeEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Client cannot forge phoneVerified = true
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner contacts & synced_contacts
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc(BOB_UID).set({
      userId: ALICE_UID,
      contactUid: BOB_UID,
      displayName: "بوب",
      source: "contacts_sync",
      createdAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("synced_contacts").doc(fakePhoneHash).set({
      userId: ALICE_UID,
      displayName: "بوب",
      phoneHash: fakePhoneHash,
      matchedUid: BOB_UID,
      matchedDisplayName: "بوب",
      updatedAt: ts,
    })
  );

  // Bob cannot read Alice's synced contacts
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("synced_contacts").doc(fakePhoneHash).get()
  );

  // chat_directory rejects raw email or phoneNumber PII
  await assertFails(
    aliceDb.collection("chat_directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد",
      email: "ahmad@example.com",
      lastSeenVisibility: "all",
      photoVisibility: "all",
      statusVisibility: "all",
      whoCanMessage: "all",
      whoCanAddToGroups: "all",
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chat_directory").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      displayNameLower: "احمد الشامي",
      searchTokens: ["اح", "احم", "احمد"],
      lastSeenVisibility: "all",
      photoVisibility: "all",
      statusVisibility: "all",
      whoCanMessage: "all",
      whoCanAddToGroups: "all",
      whoCanFindMe: "all",
      searchableByName: true,
      searchableByPhone: true,
      searchableByEmail: true,
      updatedAt: ts,
    })
  );

  // Bounded query on chat_directory succeeds; unbounded list fails
  await assertSucceeds(
    bobDb.collection("chat_directory").where("searchTokens", "array-contains", "احمد").limit(15).get()
  );
  await assertFails(bobDb.collection("chat_directory").get());

  // phone_lookup allows exact get, forbids list
  await assertSucceeds(
    aliceDb.collection("phone_lookup").doc(fakePhoneHash).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("phone_lookup").doc(fakePhoneHash).get());
  await assertFails(bobDb.collection("phone_lookup").get());
});

test("Sham Chat enforces participant isolation and silent blocking at Firestore level", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 4000);
  const chatId = "direct_alice_bob";

  await assertSucceeds(
    aliceDb.collection("sham_chats").doc(chatId).set({
      chatType: "direct",
      title: "أحمد و بوب",
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID, BOB_UID],
      directUserA: ALICE_UID,
      directUserB: BOB_UID,
      lastMessageText: "مرحباً",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    bobDb.collection("sham_chats").doc(chatId).collection("messages").doc("m1").set({
      chatId,
      senderId: BOB_UID,
      senderName: "بوب",
      messageType: "text",
      text: "أهلاً أحمد",
      edited: false,
      deletedForEveryone: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice silently blocks Bob
  const blockId = `${ALICE_UID}__${BOB_UID}`;
  await assertSucceeds(
    aliceDb.collection("blocks").doc(blockId).set({
      blockerUid: ALICE_UID,
      blockedUid: BOB_UID,
      blockedName: "بوب",
      createdAt: ts,
    })
  );

  // Blocked user cannot read blocker's block record (silent blocking)
  await assertFails(bobDb.collection("blocks").doc(blockId).get());

  // Bob can no longer send a message in direct chat once blocked
  await assertFails(
    bobDb.collection("sham_chats").doc(chatId).collection("messages").doc("m2").set({
      chatId,
      senderId: BOB_UID,
      senderName: "بوب",
      messageType: "text",
      text: "محاولة إرسال بعد الحظر",
      edited: false,
      deletedForEveryone: false,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Statuses except exclusion and owner-only Support Tickets enforce standalone authorization", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 3000);
  const expires = new Date(Date.now() + 86_400_000);

  // Alice excludes Bob explicitly
  await assertSucceeds(
    aliceDb.collection("sham_statuses").doc("st_1").set({
      ownerId: ALICE_UID,
      ownerName: "أحمد",
      statusType: "text",
      caption: "حالة خاصة",
      audienceMode: "except",
      allowedViewerIds: [],
      excludedViewerIds: [BOB_UID],
      viewerIds: [],
      viewerNames: {},
      expiresAt: expires,
      createdAt: ts,
    })
  );
  await assertFails(bobDb.collection("sham_statuses").doc("st_1").get());

  // Alice files a support ticket; Bob cannot view it; Alice can add user reply but never forge fromAdmin=true
  await assertSucceeds(
    aliceDb.collection("support_tickets").doc("tk_1").set({
      trackingCode: "SUP-1001",
      userId: ALICE_UID,
      userName: "أحمد",
      category: "technical",
      subject: "استفسار تقني",
      description: "أحتاج مساعدة في ربط الحساب",
      status: "open",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("support_tickets").doc("tk_1").get());

  await assertSucceeds(
    aliceDb.collection("support_tickets").doc("tk_1").collection("replies").doc("rep_1").set({
      ticketId: "tk_1",
      senderId: ALICE_UID,
      senderName: "أحمد",
      fromAdmin: false,
      body: "تحديث إضافي من صاحب التذكرة",
      createdAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("support_tickets").doc("tk_1").collection("replies").doc("rep_fake").set({
      ticketId: "tk_1",
      senderId: ALICE_UID,
      senderName: "أحمد",
      fromAdmin: true,
      body: "محاولة انتحال رد إداري",
      createdAt: ts,
    })
  );
});

test("Account management: username uniqueness, duplicate lookup hijack prevention, email verified claim & session epoch", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "ahmad@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@example.com",
    email_verified: true,
  }).firestore();
  const ts = new Date(Date.now() - 4000);
  const usernameHash = "b".repeat(64);
  const emailHash = "c".repeat(64);

  // Alice creates Google-authenticated profile with verified email + unique username + minSessionEpoch
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      username: "Ahmad_Sham",
      usernameLower: "ahmad_sham",
      email: "ahmad@example.com",
      emailVerified: true,
      minSessionEpoch: 1,
      hideNotificationPreview: false,
      fontFamilyKey: "THULUTH",
      fontScale: 1.0,
      fontWeightLevel: 400,
      preferredModel: "SHAM",
      merchantModeEnabled: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice claims username and email locks
  await assertSucceeds(
    aliceDb.collection("username_lookup").doc(usernameHash).set({
      userId: ALICE_UID,
      usernameLower: "ahmad_sham",
      displayName: "أحمد الشامي",
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("email_lookup").doc(emailHash).set({
      userId: ALICE_UID,
      displayName: "أحمد الشامي",
      updatedAt: ts,
    })
  );

  // Bob CANNOT hijack or overwrite Alice's username or email lookup entries
  await assertFails(
    bobDb.collection("username_lookup").doc(usernameHash).set({
      userId: BOB_UID,
      usernameLower: "ahmad_sham",
      displayName: "سارق",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    bobDb.collection("email_lookup").doc(emailHash).set({
      userId: BOB_UID,
      displayName: "سارق",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("username_lookup").get()); // list disabled

  // Bob cannot modify Alice's user document and Alice cannot forge phoneVerified
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "مخترق",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phoneNumber: "+963990000000",
      phoneVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice can bump minSessionEpoch to sign out other devices
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      minSessionEpoch: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Invalid username characters rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      username: "bad name!",
      usernameLower: "bad name!",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Sham Chat allows location messageType for unblocked participants", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 4000);
  const chatId = "direct_loc_test";

  await assertSucceeds(
    aliceDb.collection("sham_chats").doc(chatId).set({
      chatType: "direct",
      title: "محادثة مواقع",
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID, BOB_UID],
      directUserA: ALICE_UID,
      directUserB: BOB_UID,
      lastMessageText: "📍 دمشق",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("sham_chats").doc(chatId).collection("messages").doc("loc_1").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "أحمد",
      messageType: "location",
      text: "ساحة الأمويين",
      mediaData: "33.513807,36.276528",
      mediaName: "ساحة الأمويين",
      edited: false,
      deletedForEveryone: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Zero-trust Admin Panel enforces moderation, ban restrictions, announcements, and rejects self-promotion", async () => {
  const ADMIN_UID = "verified_admin_uid";
  const ts = new Date(Date.now() - 5000);

  const DOC_ADMIN_UID = "doc_only_admin_uid";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("admins").doc(ADMIN_UID).set({ role: "admin", grantedAt: ts });
    await ctx.firestore().collection("admins").doc(DOC_ADMIN_UID).set({ role: "admin", grantedAt: ts });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { admin: true }).firestore();
  const docAdminDb = testEnv.authenticatedContext(DOC_ADMIN_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Normal user CANNOT self-promote or list admins; both claim-based and doc-only admins can verify /admins/{uid}
  await assertFails(aliceDb.collection("admins").doc(ALICE_UID).set({ role: "admin" }));
  await assertFails(aliceDb.collection("admins").get());
  await assertSucceeds(adminDb.collection("admins").doc(ADMIN_UID).get());
  await assertSucceeds(docAdminDb.collection("admins").doc(DOC_ADMIN_UID).get());
  await assertSucceeds(
    docAdminDb.collection("app_announcements").doc("ann_doc_admin").set({
      title: "إعلان من مشرف قاعدة البيانات",
      body: "تأكيد عمل /admins/{uid}",
      severity: "info",
      active: true,
      createdBy: DOC_ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice files a report and support ticket
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_admin_1").set({
      trackingCode: "RPT-901",
      reporterId: ALICE_UID,
      reporterName: "أحمد",
      targetType: "user",
      targetId: BOB_UID,
      category: "abuse",
      description: "سلوك مسيء في الدردشة",
      status: "pending",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("support_tickets").doc("tk_admin_1").set({
      trackingCode: "SUP-901",
      userId: ALICE_UID,
      userName: "أحمد",
      category: "technical",
      subject: "مشكلة خرائط",
      description: "تفاصيل المشكلة",
      status: "open",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot inspect Alice's report or moderate it
  await assertFails(bobDb.collection("reports").doc("rep_admin_1").get());
  await assertFails(
    bobDb.collection("reports").doc("rep_admin_1").update({
      status: "resolved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified admin CAN moderate report and answer support ticket
  await assertSucceeds(
    adminDb.collection("reports").doc("rep_admin_1").update({
      status: "resolved",
      adminNote: "تمت مراجعة البلاغ واتخاذ الإجراء",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    adminDb.collection("support_tickets").doc("tk_admin_1").collection("replies").doc("adm_rep_1").set({
      ticketId: "tk_admin_1",
      senderId: ADMIN_UID,
      senderName: "إدارة Sham AI",
      fromAdmin: true,
      body: "تم حل المشكلة.",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("support_tickets").doc("tk_admin_1").update({
      status: "answered",
      lastReplyPreview: "تم حل المشكلة.",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin publishes announcement; signed-in user reads it; non-admin cannot write/delete announcements
  await assertSucceeds(
    adminDb.collection("app_announcements").doc("ann_live_1").set({
      title: "تحديث Sham AI",
      body: "تم تفعيل خرائط شام الجديدة",
      severity: "info",
      active: true,
      createdBy: ADMIN_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("app_announcements").doc("ann_live_1").get());
  await assertFails(
    aliceDb.collection("app_announcements").doc("ann_fake").set({
      title: "مزيف",
      body: "محتوى",
      severity: "info",
      active: true,
      createdBy: ALICE_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin bans Bob -> Bob can read his own ban record, Alice cannot read banned_users, Bob cannot create statuses or chats
  await assertSucceeds(
    adminDb.collection("banned_users").doc(BOB_UID).set({
      targetUid: BOB_UID,
      displayName: "بوب",
      reason: "إساءة متكررة",
      bannedBy: ADMIN_UID,
      createdAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("banned_users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("banned_users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("banned_users").get());
  await assertFails(
    bobDb.collection("sham_statuses").doc("st_banned_bob").set({
      ownerId: BOB_UID,
      ownerName: "بوب",
      statusType: "text",
      caption: "محاولة نشر بعد الحظر",
      audienceMode: "all",
      viewerIds: [],
      expiresAt: new Date(Date.now() + 86_400_000),
      createdAt: ts,
    })
  );
});
