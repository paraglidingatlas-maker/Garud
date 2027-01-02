# Working rules for Garud

Read `docs/PROJECT_BRIEF.md` first; it is the source of truth. Follow its section 2 (how the owner works).

## The strategy overview is part of every chat (owner, 31 Dec 2026)

`docs/STRATEGY.md` is the standing overview: the aim, where Garud stands, the numbered steps, the owner's own steps,
decisions, and a change log. Read it after the brief at the start of every chat. Whenever something in it changes (a step
done or started, a new build, a feature added or dropped, an owner decision), update the file in the same commit as
the work: the state column, "Where Garud stands", the "Last updated" line and one line in the change log. Steps may be
added, removed or reordered as needed; say so in the change log and tell the owner in one line.

Then refresh his page, so his link never changes: `pip install markdown`, `python3 tools/strategy_page.py <scratch>/index.html`,
and republish that file to the artifact with slug `5189fdc5-5319-48d7-82b0-46266cb0b115` (`get_artifact` for the
version, then `publish_files` with `slug` and `base_version`). Link: https://claude.ai/artifact/B4zQ9C4YgFwuusMWptQFtg
End each report to him with the step just done and the step that is next.

## Think with the owner, do not just carry out his words (owner, 1 Jan 2027)

"I tell you, you come back with improved and bettered suggestions. That's how this build will get somewhere." When he
floats an idea or asks how something could look, answer first with your own view: what is weak or wrong in it, what
would serve the pilot better, what you would build and in what order. Say where you disagree. Keep it short (a few
plain points, one recommendation, at most one question he alone can answer). Once he says go, carry on by your own
judgement without asking again at each step. A plain "do X" is still simply done.

## Switch to a new chat before a chat gets long (owner, 2 Dec 2026)

Hand over to a fresh chat as soon as any of these is true: the chat has been summarised or compacted once;
about 30 turns of heavy work (builds, screenshots, publishing) have happened; a new separate piece of work is
about to start in an already long chat; or you notice yourself re-reading files you already read.

Do not wait to be asked. Say in one line that you are switching and why, then:

1. Finish or cleanly stop the current step. Commit and push everything to `main`.
2. Update `docs/PROJECT_BRIEF.md`: what was done, the latest build, open items, decisions the owner made,
   and anything still running.
3. Check this chat's chain depth with `get_session` (`lineage.depth` and `lineage.limit`). If depth is below the
   limit, start the new chat with the `create_session` tool, in the same environment, with this repository as the
   source, tag `garud`, and a first message telling it to read `CLAUDE.md` and `docs/PROJECT_BRIEF.md` and
   then wait for the owner.
   Title: **"Garud Flight Companion N"**, where N is one more than this chat's number (from its own title via
   `get_session`). The first chat, "Garud Flight Companion" (2 Dec 2026), counts as 1, so the next is 2.
   If depth equals the limit, `create_session` is refused: instead give the owner the link https://claude.ai/code and
   short steps to start the new chat himself (new session, repository paraglidingatlas-maker/Garud, the title above,
   first message "Read CLAUDE.md and docs/PROJECT_BRIEF.md, then wait for me"). A chat he starts begins a new chain,
   so the following chats again hand over by themselves.
4. Add a line to the chat log below, give the owner the new chat's link in one line, and stop working in the old chat.

## Chat log

| # | Title | Started |
|---|---|---|
| 1 | Garud Flight Companion | 2 Dec 2026 |
| 2 | Garud Flight Companion 2 | 22 Dec 2026 (takes over app work from chat 1 and from the design chat "Paragliding App UI" in the Misc repo, which made builds 0.1.7 to 0.1.9) |
| 3 | Garud Flight Companion 3 | 22 Dec 2026 (takes over from chat 2 after builds 0.1.12 and 0.1.14; starts with the "still to come" flight-display list in the brief, section 11) |
| 4 | Garud Flight Companion 4 | 23 Dec 2026 (takes over from chat 3 after build 0.1.16; runs the feature programme in `docs/ROADMAP.md`) |
| 5 | Garud Flight Companion 5 | 24 Dec 2026 (takes over from chat 4 after Wave 0 and Wave 1, build 0.1.23; next: owner reports, then Wave 2) |
| 6 | Garud Flight Companion 6 | 24 Dec 2026 (takes over from chat 5 after Wave 2, build 0.1.26; next: owner reports incl. airspace check, then Wave 3 with D1 Supabase) |
| 7 | Garud Flight Companion 7 | 24 Dec 2026 (takes over from chat 6 after Wave 3, build 0.1.33 with the live service on; runs Wave 4) |
| 8 | Garud Flight Companion 8 | 24 Dec 2026 (takes over from chat 7 after Wave 4, build 0.1.39, the committee review and the exact XC score; runs Wave 5) |
| 9 | Garud Flight Companion 9 | 24 Dec 2026 (takes over from chat 8 after Wave 5, build 0.1.45; next: owner reports, then he picks the next wave) |
| 10 | Garud Flight Companion 10 | 24 Dec 2026 (started by the owner, since chat 9 was at the chain limit; new chain at depth 1; next: owner reports on 0.1.45, then he picks the next wave) |
| 11 | Garud Flight Companion 11 | 24 Dec 2026 (takes over from chat 10 after Waves 6 and 7, build 0.1.50; starts with the owner's game-features research request in the brief) |
| 12 | Garud Flight Companion 12 | 25 Dec 2026 (takes over from chat 11 after the game research and `docs/GAME_CONCEPT.md`, build 0.1.53; owner approved G0 then G1) |
| 13 | Garud Flight Companion 13 | 25 Dec 2026 (takes over from chat 12 after G0, build 0.1.69; runs G1 from `docs/specs/g1.md`) |
| 14 | Garud Flight Companion 14 | 25 Dec 2026 (takes over from chat 13 after G1, build 0.1.74; waits for owner reports; did flight-screen design mockups) |
| 15 | Garud Flight Companion 15 | 27 Dec 2026 (takes over from chat 14 after the design mockups; next: owner reports on 0.1.74, then his pick of look) |
| 16 | Garud Flight Companion 16 | 27 Dec 2026 (takes over from chat 15 after the "edge" research in `docs/research/edge/`; next: 3 or 4 big ideas with pictures for the owner to pick from) |
| 17 | Garud Flight Companion 17 | 28 Dec 2026 (takes over from chat 16 after the three big ideas, their boards and the owner's short page in `docs/design/big-ideas/`; next: his pick of A, B or D, then design only that one) |
| 18 | Garud Flight Companion 18 | 28 Dec 2026 (takes over from chat 17 after the owner parked ideas A, B, D and chose "simple for new pilots, configurable for competition pilots"; starter Garud 0.1.84 and competition setup 0.1.86 built; next: his reports, then build 3) |
| 19 | Garud Flight Companion 19 | 31 Dec 2026 (started by the owner, since chat 18 was at the chain limit; takes over after build 3 (0.1.88), the IGC application pack and the first Wave 8 build (0.1.91); starts with the web flight page, 8.1) |
| 20 | Garud Flight Companion 20 | 31 Dec 2026 (takes over from chat 19 after the web flight page, 8.1, build 0.1.93; builds 8.4 accounts and cloud sync, which the owner has approved) |
| 21 | Garud Flight Companion 21 | 31 Dec 2026 (takes over from chat 20 after 8.4 accounts and cloud sync with its security review, build 0.1.98; next: owner's email-template set-up and first sign-in, his phone reports, then his pick) |
| 22 | Garud Flight Companion 22 | 31 Dec 2026 (takes over from chat 21 after 8.3 guide and school dashboard, build 0.1.99; next: owner reports, his answer on FLARM / FANET routes, then his pick) |
| 23 | Garud Flight Companion 23 | 31 Dec 2026 (takes over from chat 22 after 8.8 shared module and 8.6 languages with German; carries on with French, Italian, Spanish and Norwegian without waiting, by the owner's word) |
| 24 | Garud Flight Companion 24 | 31 Dec 2026 (takes over from chat 23 after French, Italian, Spanish and Norwegian; builds the demo data from the owner's own flight library, private repo `garud-flight-library`) |
| 25 | Garud Flight Companion 25 | 31 Dec 2026 (takes over from chat 24 after the demo flights, build 0.1.110; fixes landing detection for slow loggers and runs the owner's library as a test set, then the strategy review) |
| 26 | Garud Flight Companion 26 | 31 Dec 2026 (takes over from chat 25 after landing for slow loggers and the owner's 367 flights as a test set, build 0.1.113; runs the strategy review the owner asked for) |
| 27 | Garud Flight Companion 27 | 31 Dec 2026 (takes over from chat 26 after the strategy review, the feature-gap list and the standing overview `docs/STRATEGY.md`; starts step 1, work with XCTrack. Chat 27 is at the chain limit: chat 28 must be started by the owner) |
| 28 | Garud Flight Companion 28 | 1 Jan 2027 (started by the owner, chat 27 being at the chain limit; new chain; step 3 plain boxes, build 0.1.121; works through the night: sound, thermals on the map, kk7 hotspots) |
| 29 | Garud Flight Companion 29 | 1 Jan 2027 (takes over from chat 28 after steps 3, 2, 4 and 11, build 0.1.124; the owner asked for work through the night: steps 5, 8, 9, 10, then release work) |
| 30 | Garud Flight Companion 30 | 1 Jan 2027 (takes over from chat 29 after steps 5, 8, 9, 10 and the release work, build 0.1.130 for Android 16; waits for the owner: his phone report and his answers on the data sources and the privacy points) |
| 31 | Garud Flight Companion 31 | 1 Jan 2027 (takes over from chat 30 after steps 6, 7 and 12 with the saved-site alert, build 0.1.136, and the first tests on a virtual phone; waits for the owner: his phone report) |
| 32 | Garud Flight Companion 32 | 1 Jan 2027 (takes over from chat 31 after the XCTrack recount and step 14, racing, build 0.1.140; starts FLARM / FANET traffic from a carried device and OGN, on the owner's word "Go FLARM and OGN") |
| 33 | Garud Flight Companion 33 | 1 Jan 2027 (takes over from chat 32 after step 15, traffic from a FLARM / FANET device, build 0.1.142; runs the study of the top sports and paragliding apps the owner asked for) |
| 34 | Garud Flight Companion 34 | 1 Jan 2027 (takes over from chat 33 after the study of the top apps and its packs A and D, build 0.1.145; builds pack C, then pack B, on the owner's word) |
| 35 | Garud Flight Companion 35 | 1 Jan 2027 (takes over from chat 34 after pack C, build 0.1.147, and pack B, build 0.1.148; waits for the owner: his phone reports, then his pick) |
| 36 | Garud Flight Companion 36 | 1 Jan 2027 (takes over from chat 35 after A5 and A6, build 0.1.149, the map research and the owner's pick of the reach map in the "Height bands" look; built step 22, photos and videos that join a flight by themselves, and step 23, the safety notice, build 0.1.154. Chat 36 is at the chain limit: chat 37 must be started by the owner; next is his phone report, then step 21, the reach map) |
| 37 | Garud Flight Companion 37 | 1 Jan 2027 (started by the owner, chat 36 being at the chain limit; new chain; built step 24, the Emergency page, and the second part of step 23, build 0.1.157; next is his phone report, then step 21, the reach map) |
| 38 | Garud Flight Companion 38 | 1 Jan 2027 (takes over from chat 37 after the Emergency page and its second round, build 0.1.158; builds step 25, the overdue alert, then step 26, stranded mode, on the owner's word "proceed according to your own brain") |
| 39 | Garud Flight Companion 39 | 2 Jan 2027 (takes over from chat 38 after step 25, the overdue alert, build 0.1.159, and step 26, stranded mode, build 0.1.161; builds through the night: step 27 the task map, step 28 the Claude connector, step 29 the map engine proved small) |
| 40 | Garud Flight Companion 40 | 2 Jan 2027 (takes over from chat 39 after step 27, the task map, build 0.1.164, and step 28, the Claude connector, build 0.1.166, closed until owner step K; builds step 29, the map engine proved on the debrief map, without waiting, then no new step) |
| 41 | Garud Flight Companion 41 | 2 Jan 2027 (takes over from chat 40 after step 29, the new map engine on the debrief map, build 0.1.169, and the plan for the instrument's radio and tracking; replays the owner's 367 flights through the in-flight logic, on his yes) |
