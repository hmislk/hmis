# Analyzer simulator

This tool acts as a lab analyzer. It sends ASTM or HL7 messages on TCP to a middleware program, asks for orders, and reads the answers.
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

**HL7 version 2 on TCP (MLLP)**

- A message is `0x0B`, the segments, `0x1C 0x0D`. Each segment ends with CR.
- The answer has the message number (MSH-10) of the message in MSA-2. The codes AA and CA mean accepted. AE, AR, CE and CR mean refused.
- To ask for orders, the analyzer sends a query (QBP). The answer has the orders.
- The tool reads one answer for each message.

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
| `astm` | `recordsPerFrame`: `one` or `all`. `frameText`: the limit of the text of a frame. Time limits |
| `hl7` | `answer`: `mllp`, `text` (no frame) or `none`. `answerSeconds`. `maxMessageBytes` |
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

The marks in a layout are `{{sampleId}}`, `{{now}}`, `{{controlId}}`, and in `each` also `{{n}}`, `{{code}}`, `{{value}}` and `{{unit}}`.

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

"Profile only" means that the engines and the profile format are sufficient. We checked this on paper against the parser of the middleware.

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
| `SwelabLumi` | To do | HL7. The HL7 engine needs one more kind of answer |
| `HumaStar600` | To do | ASTM variant, on a serial port |
| `Dimension_Clinical_Chemistry_System` | To do | Maker protocol engine, and a serial port. The analyzer asks the middleware for work again and again |
| `AutoLumo` | To do | Maker protocol engine: text commands in braces, on TCP |
| `BioRadD10` | To do | Maker protocol engine: the analyzer is a web server with a result page and PDF reports |
| `SmartLytePlus` | To do | Maker protocol engine: the analyzer sends a web form (HTTP POST) |
| `HumaLyte` | To do | The same engine as `SmartLytePlus` |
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
| `ansim/hl7_link.py`, `ansim/hl7.py` | HL7: MLLP frames and answers, messages |
| `ansim/records.py` | Fields, components and places such as `O-3.1`, for both protocols |
| `ansim/profile.py`, `ansim/wire.py` | Reads a profile, builds its messages, and joins it with an engine |
| `ansim/runner.py`, `ansim/peer.py` | The analyzer side and the test peer |
