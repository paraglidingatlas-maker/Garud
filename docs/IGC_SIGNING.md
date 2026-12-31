# Signed IGC: the application pack

Prepared 31 December 2026 (chat 18). Purpose: get Garud's own tracklogs accepted as valid by XContest, by the other
online contests and by CIVL competitions. Today they are not: the file has no security record (G record).

**Read this first: what is checked and what is not.** fai.org and vali.fai-civl.org refused automated reading from
the cloud box (HTTP 403 and 503), so the official pages below were **not read**. The process here comes from the
public source code of the CIVL validation server (github.com/arieck/vali3) and from another open project's write-up
of the same route (github.com/DangerMonkeys/leaf, issue 389), plus search summaries of the FAI pages. Everything
marked "to confirm" must be checked by a person on the official page before sending.

## 1. How acceptance works (in plain words)

1. Every IGC file starts with a line naming its maker: `A` plus a three-letter code. Phone apps and other
   unofficial recorders use a code starting with `X` (XCTrack is XCT, FlySkyHy is XFH, Gaggle is XGA).
2. The file ends with a signature (the G record) made by the app with a secret key.
3. XContest and the other contests send each uploaded file to CIVL's **Open Validation Server**
   (vali.fai-civl.org). The server reads the three-letter code, runs that maker's small checking program
   (`vali-xxx.exe`, a Windows program supplied by the maker), and answers PASSED or FAILED.
4. So an app needs three things: its **own code**, a **signature in the file**, and its **checking program installed
   on the CIVL server**. CIVL does not test the app; the maker certifies it himself (self-certification).
5. For FAI Category 1 championships there is one more step: a signed conformity declaration under Sporting Code
   Section 7H, sent with a sample file, after which the app is listed on FAI's "XC Instruments Accepted" page.

## 2. A fault found in Garud today

Garud writes `AXGDGARUD` as its first line (`data/Igc.kt`, `A_RECORD`). **XGD is not free: it belongs to GPSDump.**
A contest that validates a Garud file therefore runs GPSDump's checker on it, and it fails. This has done no harm so
far (the file is unsigned and would be refused anyway), but the code must change as soon as CIVL allocates one.
Do not pick one ourselves: that is the same mistake.

Codes seen as taken in the server's list (2026): XGD GPSDump, XGA Gaggle, XLF LogFly, XCT XCTrack, XFH, XCM, XMX and
about 45 more. **Not seen in the list: XGR.** Ask for XGR ("Garud"), with XGU and XRD as second and third choice.

## 3. The steps, in order

| # | Step | Who | State |
|---|---|---|---|
| 1 | Ask CIVL for a three-letter code. The request must come from the developer, not a pilot | Owner sends, text in section 4 | Ready to send |
| 2 | Build the signature into the app and change the first line to the new code | Claude | Waits for step 1 (about one working session) |
| 3 | Build the checking program `vali-xxx.exe` (Windows, 64-bit, prints PASSED or FAILED) | Claude | Waits for step 1; can be drafted before |
| 4 | Send CIVL the checking program and sample files through their support site | Owner sends, Claude prepares | After 2 and 3 |
| 5 | CIVL installs it; test an upload on XContest | Owner | After 4 |
| 6 | Category 1 only: sign the Section 7H conformity declaration, send it with a sample file | Owner | Later, when a competition pilot asks |

Where to send (to confirm on the page itself):
- Code request and checking program: the contact form at http://vali.fai-civl.org/contact.html, or a ticket on the
  FAI CIVL support site named on https://www.fai.org/page/civl-xc-instrument-accepted
- Conformity declaration form and the list of accepted instruments: https://www.fai.org/page/civl-xc-instrument-accepted
- The rules: Sporting Code Section 7H, CIVL Flight Recorder Specification, newest edition, on
  https://www.fai.org/page/sporting-code-section-7

No fee was found in anything read. To confirm.

## 4. The request to send (step 1)

Written for the owner to send as himself.

> Subject: Request for an IGC manufacturer code for the Garud app (Android)
>
> Hello,
>
> I am the developer of Garud, a flight companion app for paraglider pilots on Android, published by Paragliding
> Atlas (Norway). The app records flights with GPS once a second and barometric altitude, and writes IGC files.
>
> I would like to have a three-letter manufacturer code allocated so that Garud's files can be validated by the
> Open Validation Server. My first choice is XGR. If it is not available, XGU or XRD would suit.
>
> Once I have the code I will add the G record to the files and send you the validation program (vali-xxx.exe for
> Windows 64-bit, printing PASSED or FAILED) together with sample files that pass and fail.
>
> Could you also tell me:
> 1. whether you have requirements for the validation program beyond the above (command line, output, signing);
> 2. where to send it when it is ready;
> 3. whether I should send the Section 7H conformity declaration at the same time or separately.
>
> App details: package com.paraglidingatlas.garud, Android 8 and later, currently in closed testing.
> Source of the IGC writer and a sample file are available on request.
>
> Thank you for your help.
>
> Aninder Singh
> Paragliding Atlas
> paraglidingatlas.com

## 5. What will be built (steps 2 and 3)

- **Header:** first line `A` + new code + a serial for the install, then the header lines a contest expects and Garud
  lacks today: firmware (app version), hardware (phone model), GPS receiver, pressure sensor, and the altitude
  datum lines. Exact list from Section 7H, to confirm.
- **Signature:** a keyed hash (HMAC-SHA256 is the usual choice; the Leaf write-up cites Section 7H 3.1.4.3 for it, to
  confirm) over the header and fix lines, written as `G` lines at the end. Any edit to the file breaks it.
- **Key:** the same secret sits in the app and in the checking program. A phone app cannot keep a secret from a
  determined person; every app on the list has this limit and CIVL accepts it. The key is kept out of the public
  repository (a CI secret, as the OpenAIP key is), and the code that uses it is obscured in the release build.
- **Only real flights are signed:** simulated and sample flights, imported files and files re-saved with a changed
  pilot or glider line get no valid signature. The signing happens once, when the recording ends.
- **Checking program:** a small command-line program, built for Windows 64-bit, plus unit tests that sign a file,
  pass it, change one character, and fail it.
- **Old flights:** flights recorded before this stay unsigned. They cannot be signed afterwards.

## 6. Risks and open points

- The official pages were not read (see the top). The owner, or a chat with a browser, should open the three links
  in section 3 before sending.
- XGR may be refused or taken since the list was read.
- The repository is public. The key must never be committed, and the checking program must be built from a private
  place or with the key injected at build time.
- An app in "closed testing" may be asked to wait until it is published. If so, the request still reserves the code.
- Category 1 listing may ask for more (pressure altitude rules, fix rate, the declaration). Not needed for XContest.
