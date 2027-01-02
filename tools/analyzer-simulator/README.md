# Analyzer simulator

This tool acts as a lab analyzer. It sends ASTM or HL7 messages, web forms or the messages of a maker protocol on TCP to a middleware program. It asks for orders and reads the answers.
Use it to test a middleware when you have no analyzer.

It does not send anything to HMIS. The middleware simulator (issue #27254) does that.

**Use a test system only.** A middleware that belongs to a live system saves the synthetic results there.
The tool connects only to this computer, unless you add `--allow-remote`.

## What you need

Python 3.8 or later, on Windows or Linux. No other package is necessary. On Windows, write `py` in place of `python3`.

## Try it

This command needs no other program. It runs all cases of one analyzer against a small test peer.

```
python3 tools/analyzer-simulator/simulate.py try indiko-plus
```

Add `--trace` to see all bytes. The arrow `-->` shows what the program that you started sends.

## Run

1. Start the middleware. Connect it to a test server.
2. Send the cases:

   ```
   python3 tools/analyzer-simulator/simulate.py send indiko-plus normal repeat --port 5000 --sample SAMPLE_NUMBER
   ```

   `SAMPLE_NUMBER` is the number of a sample that you made on the test server.
   The ports in the profiles are examples only. Use the port in the settings of your middleware.

3. Look in the test server for the results of the sample.

| Command | Use |
|---|---|
| `list` | Shows the profiles |
| `list PROFILE` | Shows the cases, the notes and what is not verified |
| `show PROFILE CASE` | Shows the messages of a case, with no connection |
| `try PROFILE [CASE ...]` | Runs cases against the test peer |
| `send PROFILE CASE ...` | Connects to a middleware and runs the cases. `all` runs all of them |
| `serve PROFILE CASE ...` | Waits for a middleware that connects to the analyzer, then runs the cases |
| `peer PROFILE` | Acts as the middleware side on a port, or connects with `--connect HOST:PORT` |

| Option | Use |
|---|---|
| `--sample N` | The sample number of the cases. It must never be the number of a real patient sample |
| `--unknown-sample N` | A number that the test server does not have |
| `--wait SECONDS` | One time limit for all answers. The profile has the limits of the standard |
| `--limit SECONDS` | The total time of one case, with the wait for the connection. The default is 120 |
| `--middleware NAME` | For `send` and `serve`: the program that you test. `list PROFILE` shows the names. Its known defects are then shown apart from the failures |
| `--fault NAME` | For `try` and `peer`: the peer is `busy`, answers `nak`, `refuse`s or stays `silent` |

The last line shows the number of cases that passed, that showed a known defect, and that failed.

| Last line | Exit code | Meaning |
|---|---|---|
| `PASSED` | 0 | Each message had the expected answer on the analyzer side |
| `FAILED` | 1 | One case or more failed. The output shows the case and the reason |
| `KNOWN DEFECTS` | 3 | No case failed, but the program of `--middleware` showed a defect that the profile lists |
| `ERROR` | 2 | The tool stopped. The message gives the reason |

A request for orders passes only when the complete answer has the correct type and the orders of the correct sample.

`PASSED` does not show that a result is in the system. Look for it in the test server.

## The cases

Each profile has these cases: `normal`, `resend` (the same bytes again), `repeat` (a new value, 10 minutes later), `unknown-sample`, `control`, `calibrator`, `text-result`, `order-request` and `error`. A profile can have more.
When a format cannot carry a case, the profile gives the reason. `list PROFILE` shows it.

## For developers of other middleware

1. Run `peer PROFILE` in one window and `send PROFILE all` in a second window. Now you see both sides of a correct conversation.
2. Start your middleware in place of the peer. Use `--trace`.
3. Start with `normal`. Then run `order-request`, and then the other cases.
4. If your middleware connects to the analyzer, use `serve` in place of `send`.
5. Run `error`. For an ASTM profile, also run `error-checksum`. A receiver that follows the standard answers a wrong checksum with NAK. The tool then sends the frame again.
6. Do not use `--middleware`. It is for the programs that the profile names.

The engines follow these rules.

**ASTM (CLSI LIS01 and LIS02)**

- The sender starts with ENQ and waits for ACK. It sends frames and waits for ACK after each frame. It ends with EOT.
- A frame is `STX`, frame number, text, `ETX` or `ETB`, checksum, `CR`, `LF`. `ETB` means that the text continues in the next frame.
- The frame number starts at 1. After 7 comes 0.
- The checksum is the sum of all bytes after `STX`, up to and with `ETX` or `ETB`, modulo 256, as two hexadecimal digits.
- After NAK the sender sends the same frame again. It sends a frame 6 times in total, and then it stops. The time limits are 15 seconds for an answer and 30 seconds for a frame.
- When both sides send ENQ at the same time, the analyzer goes first and the middleware receives.
- The receiver drops a frame that arrives two times with the same number. It answers NAK to a frame with no number.
- A message is not complete when its last frame was refused, or when it has no L record.
- To ask for orders, the analyzer sends a Q record. After EOT the middleware starts its own transmission with the order records.
- Stream mode (`"link": "stream"`) does not follow the standard. The analyzer sends ENQ, frames with no frame number, and EOT. It waits for no answer, and each message ends with the outcome `sent`.

**HL7 version 2 on TCP (MLLP)**

- A message is `0x0B`, the segments, `0x1C 0x0D`. Each segment ends with CR.
- The answer has the message number (MSH-10) of the message in MSA-2. The codes AA and CA mean accepted. AE, AR, CE and CR mean refused.
- To ask for orders, the analyzer sends a query (QBP). The answer has the orders.
- The tool reads one answer for each message.
- Some middleware programs send no answer message. They send one ACK byte (`0x06`) for each CR that they read: one for each segment, and one for the CR after the end byte. The answer mode is `ack-bytes`. All bytes are ACK: `accepted`. A NAK byte: `refused`. Fewer bytes in time: `no-answer`.

**Web form (HTTP POST)**

- Some analyzers send the results as a web form. The analyzer is the HTTP client, and the middleware is the web server.
- The first record of a message is the request line, such as `POST /`. Each other record is a pair `name=value`. The tool encodes only the values that come from a mark such as `{{value}}`, as a browser does. The fixed text of a record is sent as it is, so it must be encoded already: write `label=A%26B` for the value `A&B`.
- The tool opens a new connection for each request.
- A status from 200 to 299 means `accepted`. Another status means `refused`.
- A web form has no orders, so the cases `order-request` and `calibrator` are not possible.

**Maker protocols**

Some analyzers do not use ASTM or HL7. Each of these protocols has its own engine, and the profile has its settings in a part with the name of the protocol.

`autobio` (AutoLumo, TCP, the analyzer is the client):

- A message is `{COMMAND,field,...}`. A text field starts with `[S]`. A comma in a text is written as a semicolon.
- The analyzer sends the commands 1, 5, 7, 9, 11 and 19. The middleware answers with 2, 6, 8, 10 and 12. The command 19 has no answer.
- The second field of an answer is the error code. 0 means no error. For a request for orders, 1 means `no-orders`.

`diaweb` (BioRadD10, HTTP, the analyzer is the web server):

- Use `serve`. The middleware asks for the result page of a day, and then for the PDF report of each new sample. The tool makes the PDF.
- `accepted`: the middleware read the page and took each new report. `incomplete`: it did not take a report in time. `no-answer`: it did not read the page in time.
- Give a `--limit` that is longer than the time between two requests of the middleware.
- Use a new `--sample` for each case. A middleware can remember a sample number and not take its report again.

`dimension` (Dimension, a serial port on the real analyzer, TCP here):

- A message is STX, the fields with FS (`0x1C`) after each field, two checksum digits and ETX. The checksum is the sum of all bytes after STX, modulo 256.
- The analyzer sends ENQ before its first message. The middleware answers each message with ACK, and then sends N (no request), D (sample request), M (result accepted) or NAK.
- The analyzer asks for work again and again. The case `poll` does this four times.
- To test a program that uses a serial port, join the port to the tool with a serial-to-TCP bridge.

The standards are not free documents, and we did not have them here. The rules come from general knowledge of these standards and from the installed middleware. Check a detail in the standard before you depend on it.

## Add a profile

A profile is one JSON file in `profiles/`. It is data only.

1. Read the parser of the middleware. It is the specification: the profile must send what that program reads. The manual of the maker is the second source.
2. Copy the profile with the same protocol.
3. Change the parts in the table.
4. Run `list PROFILE`. It checks the file and reports a mistake.
5. Write a test in `tests/profiles/`. Restate the reading rules of the middleware, and name the source. See `restated_indiko.py`.
6. Change the state in the table of analyzer types below.

| Part | Content |
|---|---|
| `analyzerType` | The name in the analyzer list of HMIS (`Analyzer.java`) |
| `specification` | The middleware programs, their repositories, and why this parser is a good specification |
| `connection` | `role` of the analyzer: `client` or `server`. `port`. `session`: `keep` one connection, or a new one for each `message`. `encoding` |
| `astm` | `link`: `handshake` (the default) or `stream`. `recordsPerFrame`: `one` or `all`. `frameText`: the limit of the text of a frame. Time limits |
| `hl7` | `answer`: `mllp`, `text` (no frame), `ack-bytes` or `none`. `answerSeconds`. `maxMessageBytes` |
| `form` | `answerSeconds` |
| `autobio`, `diaweb`, `dimension` | The settings of a maker protocol. See the profile of the analyzer |
| `messages` | The layout: one text for each record. `{"each": [...]}` repeats records for each result |
| `fields` | The place of each value, such as `O-3.1` (record O, field 3, component 1). The tool reads orders with it, and the peer reads results |
| `tests` | The test codes, with a unit and a value |
| `testList` | How all test codes go in one field. `<<tests>>` marks the place |
| `defaults` | Values for other marks in the layout. A case or a result can change them |
| `peer` | The answers of the test peer |
| `orderAnswer` | The places that an answer with orders must have, and the values that are correct there |
| `cases` | The steps, the expected outcome (`expect`) and a note. A case that is not possible has only `notPossible` with the reason |
| `knownDefects` | In a case: the outcome that a named middleware gives in place of the expected one. `when` gives the exact values of that answer |
| `notes`, `notVerified` | What a user must know, and what nobody checked |

The marks in a layout are `{{sampleId}}`, `{{now}}`, `{{millis}}`, `{{controlId}}`, and in `each` also `{{n}}`, `{{code}}`, `{{value}}` and `{{unit}}`.

| Outcome | Meaning |
|---|---|
| `accepted` | The middleware confirmed the message. For a request: the orders of the sample arrived |
| `sent` | The message is sent. This middleware sends no answer |
| `refused` | The middleware refused the message |
| `no-answer` | No answer arrived in time |
| `incomplete` | The message with the orders is not complete |
| `not-readable` | The answer is not an ASTM or HL7 message |
| `other-message` | The answer is for another message |
| `wrong-answer` | The answer to a request has a wrong type, a wrong status or no L record |
| `wrong-sample` | The answer has orders for another sample |
| `no-orders` | The answer is correct, and it has no orders |
| `damage-missed` | The middleware accepted a frame with a wrong checksum |

When the time of a case is over, the outcome is `time-limit`. This is always a failure.

Use synthetic data only. This repository is public.
For a middleware program, name its repository only: no classes, methods or files. You can name the files of this repository.
Do not describe how a program fails. Write "Known behaviour of PROGRAM, see its source", or add it to `knownDefects`.
For a program in a private repository, write "(private repository)" and nothing about its faults that the files of this repository do not show already.
A control name must have no digits, and a sample number must never be the number of a real patient sample.

## The 18 analyzer types

| Analyzer type | State | What is missing |
|---|---|---|
| `IndikoPlus` | Profile ready | Profile `indiko-plus` (ASTM). A test with the real middleware program |
| `BA400` | Profile ready | Profile `ba400` (HL7). A test with the real middleware program |
| `Sysmex_XS_Series` | Profile ready | Profile `sysmex-xs-series` (ASTM). A test with the real middleware program |
| `XL_200` | Profile ready | Profile `xl-200` (ASTM, all records in one frame). A test with the real middleware program |
| `MaglumiX3HL7` | Profile ready | Profile `maglumi-x3` (ASTM, not HL7). It follows `ccmw-maglumi`, not `MaglumiX3`. A test with the real middleware program |
| `HumaCount5D` | Profile ready | Profile `humacount-5d` (HL7, no answer). A test with the real middleware program |
| `MindrayBC5150` | Profile ready | Profile `mindray-bc5150` (HL7, no answer, the analyzer is the TCP server). A test with the real middleware program |
| `MindrayCL1000i` | Profile ready | Profile `mindray-cl1000i` (ASTM). It follows `MindrayCL1000i`, not `ccmwMindrayCL1000i`. A test with the real middleware program |
| `SwelabLumi` | Profile ready | Profile `swelab-lumi` (HL7, one ACK byte for each segment). A test with the real middleware program |
| `HumaStar600` | Profile ready | Profile `humastar-600` (ASTM stream mode, no answer). The real analyzer uses a serial port; the profile sends the same bytes on TCP. A test with the real middleware program |
| `Dimension_Clinical_Chemistry_System` | Profile ready | Profile `dimension` (maker protocol). The real analyzer uses a serial port; the profile sends the same bytes on TCP. A test with the real middleware program |
| `AutoLumo` | Profile ready | Profile `autolumo` (maker protocol). A test with the real middleware program |
| `BioRadD10` | Profile ready | Profile `biorad-d10` (maker protocol, the analyzer is the web server). It follows `ccmw-biorad-d10-v2`. A test with the real middleware program |
| `SmartLytePlus` | Profile ready | Profile `smartlyte-plus` (web form). A test with the real middleware program |
| `HumaLyte` | Profile ready | Profile `humalyte` (web form). A test with the real middleware program |
| `Gallery_Indiko` | To do | No middleware source and no protocol document |
| `Celltac_MEK` | To do | No middleware source and no protocol document |
| `AIA_360` | To do | No middleware source and no protocol document |

## Tests of the tool

The engine tests use no profile. So a failure there is a failure of an engine, and not of a profile.

```
python3 -m unittest discover -s tools/analyzer-simulator/tests/engine
python3 -m unittest discover -s tools/analyzer-simulator/tests/profiles
```

The tests use 127.0.0.1 and free ports only.

## The code

| File | Content |
|---|---|
| `simulate.py` | The commands |
| `ansim/link.py` | One TCP connection, as client or as server |
| `ansim/frames.py`, `ansim/astm_link.py`, `ansim/astm.py` | ASTM: frames, link rules, records |
| `ansim/astm_stream.py` | ASTM stream mode |
| `ansim/form.py`, `ansim/http_link.py` | Web form: pairs, HTTP requests and answers |
| `ansim/hl7_link.py`, `ansim/hl7.py` | HL7: MLLP frames and answers, messages |
| `ansim/makers.py` | The list of the maker protocols, and the base of their profiles and test peers |
| `ansim/autobio.py` | AutoLumo commands |
| `ansim/diaweb.py`, `ansim/pdf.py` | BioRadD10: web pages and the PDF report |
| `ansim/dimension.py` | Dimension messages |
| `ansim/records.py` | Fields, components and places such as `O-3.1`, for both protocols |
| `ansim/profile.py`, `ansim/wire.py` | Reads a profile, builds its messages, and joins it with an engine |
| `ansim/runner.py`, `ansim/peer.py` | The analyzer side and the test peer |
