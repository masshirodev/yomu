# What the phone can reach

The Android app talks to `/api/phone/*` and nothing else. Every path takes
`Authorization: Bearer <YOMU_PHONE_TOKEN>`; the bridge's token does not work
here, and this one does not work at `/api/ingest`. In production an unset
`YOMU_PHONE_TOKEN` makes every path answer 503.

| Path                     | Takes                                          | Answers                                |
| ------------------------ | ---------------------------------------------- | -------------------------------------- |
| `GET /api/phone`         |                                                | `{ ok: true, dictionary }`             |
| `GET /api/phone/works`   |                                                | `{ works: [{ slug, title }] }`         |
| `GET /api/phone/names`   | `?work=<slug>`                                 | `{ names: [{ surface, reading, … }] }` |
| `GET /api/phone/define`  | `?lemma=&surface=&reading=`                    | `{ entries }`, as `/api/define`        |
| `POST /api/phone/lines`  | `{ id, text, work, title?, ts?, readMs? }`     | `{ accepted, lines: [{ id, text }] }`  |
| `POST /api/phone/events` | `{ id, type: 'lookup', lineId, payload, at? }` | `{ ok: true }`                         |

## Sending twice

`id` is the phone's own, a new one for each line and each lookup (a UUID).
Sending the same `id` again does nothing and gives the first answer back, so the
phone resends whenever it didn't hear one. The answers are kept in `deliveries`.

**A line sent again may have changed**, and then the stored one takes its later
`text` and `readMs`. The phone sends the line on screen when its game is left, so
that yomu has it; if the reader comes back to it, it is the same line, sent again
when it is over.

`readMs` is how long the line was read. The gap until the next line can't say
that on a phone, where the reader pauses yomu, moves the box or answers a
message. Without it the gap is used, as for lines from the computer.

`ts` and `at` are the phone's clock, in epoch milliseconds: when the text
settled and when the word was tapped, not when they were sent. A lookup is filed
in its line's own session, so last night's lookups delivered this morning still
belong to last night.

## Which line it was

`lines` holds the line the text is, whether it was new (`accepted: 1`) or the one
already on screen, read again after a break (`accepted: 0`). It is empty when the
text was refused: no Japanese in it, or mostly Latin letters.

`work` is required. An unknown slug starts a new story, as the bridge's does.

## Text read off a screen (`ocr`)

- Line breaks are where the game wrapped the text, so they are joined.
- No guessing at speakers: a short line without punctuation is a line.
- A story's engine markup rules don't apply; a screen shows the finished text.

## What the token doesn't do

yomu's tailnet port skips Authentik, so anything on the tailnet can open the
reader's own paths without a token. **For a lost phone, remove it from the
tailnet first**, then change `YOMU_PHONE_TOKEN`.

At `yomu.masshiro.pro` these paths stay behind Authentik, so the app uses the
tailnet address.
