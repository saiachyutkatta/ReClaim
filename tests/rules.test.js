const { initializeTestEnvironment, assertSucceeds, assertFails } = require("@firebase/rules-unit-testing");
const fs = require("fs");

let testEnv;
const uidA = "uidA", uidB = "uidB", uidC = "uidC";
const now = Date.now();

beforeAll(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: "demo-reclaim",
    database: { rules: fs.readFileSync("database.rules.json","utf8"), host: "127.0.0.1", port: 9000 },
  });

});
afterAll(async () => { await testEnv.cleanup(); });
beforeEach(async () => { await testEnv.clearDatabase(); });

describe("ReClaim DB rules", () => {
  it("unauth cannot read users", async () => {
    const db = testEnv.unauthenticatedContext().database();
    await assertFails(db.ref("users/uidA").get());
  });
  it("user can read own profile", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("users/uidA").set({ displayAlias: "A", createdAt: now });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertSucceeds(db.ref("users/uidA").get());
  });
  it("user cannot read other profile", async () => {
    const db = testEnv.authenticatedContext("uidB").database();
    await assertFails(db.ref("users/uidA").get());
  });

  // Reports
  it("auth can read reports", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("reports/r1").set({ reportId:"r1", ownerUid:"uidA", ownerAlias:"A", type:"LOST", title:"Wallet", category:"Misc", description:"long enough description", location:"lib", reportDate:now, createdAt:{ ".sv": "timestamp" }, status:"OPEN" });
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertSucceeds(db.ref("reports/r1").get());
  });
  it("non-owner cannot modify report", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("reports/r1").set({ reportId:"r1", ownerUid:"uidA", ownerAlias:"A", type:"LOST", title:"Wallet", category:"Misc", description:"long enough description", location:"lib", reportDate:now, createdAt:{ ".sv": "timestamp" }, status:"OPEN" });
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertFails(db.ref("reports/r1").update({ title:"X" }));
  });

  // Chat requests
  it("requester can create valid request", async () => {
    const db = testEnv.authenticatedContext("uidA").database();
    await assertSucceeds(db.ref("chatRequests/req1").set({ requesterUid:"uidA", ownerUid:"uidB", reportId:"r1", status:"PENDING" }));
  });
  it("invalid requester identity rejected", async () => {
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("chatRequests/req2").set({ requesterUid:"uidB", ownerUid:"uidC", reportId:"r1", status:"PENDING" }));
  });
  it("owner can accept request", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("chatRequests/req3").set({ requesterUid:"uidA", ownerUid:"uidB", reportId:"r1", status:"PENDING" });
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertSucceeds(db.ref("chatRequests/req3").update({ status:"ACCEPTED" }));
  });
  it("unauthorized user cannot change status", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("chatRequests/req4").set({ requesterUid:"uidA", ownerUid:"uidB", reportId:"r1", status:"PENDING" });
    });
    const db = testEnv.authenticatedContext("uidC").database();
    await assertFails(db.ref("chatRequests/req4").update({ status:"ACCEPTED" }));
  });
  it("invalid status transition rejected", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("chatRequests/req5").set({ requesterUid:"uidA", ownerUid:"uidB", reportId:"r1", status:"PENDING" });
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertFails(db.ref("chatRequests/req5").update({ status:"CLOSED" }));
  });

  // Conversations
  it("conversation creation requires accepted request", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("chatRequests/req6").set({ requesterUid:"uidA", ownerUid:"uidB", reportId:"r1", status:"PENDING" });
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertFails(db.ref("conversations/req6").set({ uidA:"uidB", uidB:"uidA", aliasA:"B", aliasB:"A", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } }));
  });
  it("correct participants create conversation", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("chatRequests/req7").set({ requesterUid:"uidA", ownerUid:"uidB", reportId:"r1", status:"ACCEPTED" });
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertSucceeds(db.ref("conversations/req7").set({ uidA:"uidB", uidB:"uidA", aliasA:"B", aliasB:"A", status:"OPEN", lastMessage:"", lastMessageAt:0, createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } }));
  });
  it("owner can index accepted conversation for requester and nonparticipant cannot", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("chatRequests/req8").set({ requesterUid:"uidA", ownerUid:"uidB", reportId:"r1", status:"ACCEPTED" });
    });
    const ownerDb = testEnv.authenticatedContext("uidB").database();
    await assertSucceeds(ownerDb.ref("userConversations/uidB/req8").set(true));
    await assertSucceeds(ownerDb.ref("userConversations/uidA/req8").set(true));
    const outsiderDb = testEnv.authenticatedContext("uidC").database();
    await assertFails(outsiderDb.ref("userConversations/uidA/req8").set(true));
  });
  it("both participants can read conversation and exchange messages", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("chatRequests/req9").set({ requesterUid:"uidA", ownerUid:"uidB", reportId:"r1", status:"ACCEPTED" });
    });
    const ownerDb = testEnv.authenticatedContext("uidB").database();
    const requesterDb = testEnv.authenticatedContext("uidA").database();
    await assertSucceeds(ownerDb.ref("conversations/req9").set({ uidA:"uidB", uidB:"uidA", aliasA:"B", aliasB:"A", status:"OPEN", lastMessage:"", lastMessageAt:0, createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } }));
    await assertSucceeds(ownerDb.ref("conversations/req9").get());
    await assertSucceeds(requesterDb.ref("conversations/req9").get());
    await assertSucceeds(ownerDb.ref("conversations/req9/messages/m1").set({ messageId:"m1", senderUid:"uidB", text:"hi A", sentAt:{ ".sv": "timestamp" }, messageType:"TEXT" }));
    await assertSucceeds(requesterDb.ref("conversations/req9/messages/m2").set({ messageId:"m2", senderUid:"uidA", text:"hi B", sentAt:{ ".sv": "timestamp" }, messageType:"TEXT" }));
  });
  it("nonparticipant cannot read conversation", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/c1").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidC").database();
    await assertFails(db.ref("conversations/c1").get());
  });
  it("existing conversation cannot be overwritten", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/c2").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("conversations/c2").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } }));
  });
  it("closed conversation cannot reopen", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/c3").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"CLOSED", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("conversations/c3").update({ status:"OPEN" }));
  });

  // Messages
  it("participant can send valid message", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/m1").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertSucceeds(db.ref("conversations/m1/messages/msg1").set({ messageId:"msg1", senderUid:"uidA", text:"hello", sentAt:{ ".sv": "timestamp" }, messageType:"TEXT" }));
  });
  it("nonparticipant cannot send message", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/m2").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidC").database();
    await assertFails(db.ref("conversations/m2/messages/msg2").set({ messageId:"msg2", senderUid:"uidC", text:"hi", sentAt:{ ".sv": "timestamp" }, messageType:"TEXT" }));
  });
  it("invalid sender denied", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/m3").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("conversations/m3/messages/msg3").set({ messageId:"msg3", senderUid:"uidB", text:"hi", sentAt:{ ".sv": "timestamp" }, messageType:"TEXT" }));
  });
  it("empty message denied", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/m4").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("conversations/m4/messages/msg4").set({ messageId:"msg4", senderUid:"uidA", text:"", sentAt:{ ".sv": "timestamp" }, messageType:"TEXT" }));
  });
  it("oversized message denied", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/m5").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("conversations/m5/messages/msg5").set({ messageId:"msg5", senderUid:"uidA", text:"x".repeat(1001), sentAt:{ ".sv": "timestamp" }, messageType:"TEXT" }));
  });

  // Blocking
  it("own block list access", async () => {
    const db = testEnv.authenticatedContext("uidA").database();
    await assertSucceeds(db.ref("blocks/uidA/uidB").set(true));
  });
  it("other user block list protected", async () => {
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("blocks/uidB/uidA").set(true));
  });
  it("self-blocking denied", async () => {
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("blocks/uidA/uidA").set(true));
  });
  it("blocked user cannot send message", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/b1").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
      await ctx.database().ref("blocks/uidA/uidB").set(true);
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertFails(db.ref("conversations/b1/messages/msgb").set({ messageId:"msgb", senderUid:"uidB", text:"hi", sentAt:{ ".sv": "timestamp" }, messageType:"TEXT" }));
  });

  // Read receipts
  it("participant can update own read receipt", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/r1c").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertSucceeds(db.ref("conversations/r1c/reads/uidA").set(now));
  });
  it("cannot update other participant read receipt", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("conversations/r2c").set({ uidA:"uidA", uidB:"uidB", aliasA:"A", aliasB:"B", status:"OPEN", createdAt:{ ".sv": "timestamp" }, reportId:"r1", reportTitle:"Wallet", participants:{ uidA:true, uidB:true } });
    });
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("conversations/r2c/reads/uidB").set(now));
  });

  // Abuse reports
  it("valid abuse report creation", async () => {
    const db = testEnv.authenticatedContext("uidA").database();
    await assertSucceeds(db.ref("abuseReports/ab1").set({ reporterUid:"uidA", reportedUid:"uidB", conversationId:"c1", reason:"spam", createdAt:{ ".sv": "timestamp" }, status:"OPEN" }));
  });
  it("unauthorized read abuse report denied", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("abuseReports/ab2").set({ reporterUid:"uidA", reportedUid:"uidB", conversationId:"c1", reason:"spam", createdAt:{ ".sv": "timestamp" }, status:"OPEN" });
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertFails(db.ref("abuseReports/ab2").get());
  });
  it("unauthorized modify abuse report denied", async () => {
    await testEnv.withSecurityRulesDisabled(async (ctx) => {
      await ctx.database().ref("abuseReports/ab3").set({ reporterUid:"uidA", reportedUid:"uidB", conversationId:"c1", reason:"spam", createdAt:{ ".sv": "timestamp" }, status:"OPEN" });
    });
    const db = testEnv.authenticatedContext("uidB").database();
    await assertFails(db.ref("abuseReports/ab3").update({ status:"CLOSED" }));
  });
  // Profile image
  it("owner can write profile image url", async () => {
    const db = testEnv.authenticatedContext("uidA").database();
    await assertSucceeds(db.ref("users/uidA/profileImageUrl").set("https://example.com/a.jpg"));
  });
  it("unauth cannot write profile image", async () => {
    const db = testEnv.unauthenticatedContext().database();
    await assertFails(db.ref("users/uidA/profileImageUrl").set("https://example.com/a.jpg"));
  });
  it("other user cannot write profile image", async () => {
    const db = testEnv.authenticatedContext("uidB").database();
    await assertFails(db.ref("users/uidA/profileImageUrl").set("https://example.com/a.jpg"));
  });
  it("invalid profile image url rejected", async () => {
    const db = testEnv.authenticatedContext("uidA").database();
    await assertFails(db.ref("users/uidA/profileImageUrl").set("http://insecure.com/a.jpg"));
  });

});
