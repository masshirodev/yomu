# Design brief: yomu on the phone, on top of the game

Repository: https://github.com/masshirodev/yomu (public). It's my repository and my
GitHub account is connected to claude.ai, so attach it to this session
yourself with read-only access (you never need to write to it), then make a
shallow clone and read the code. If attaching is refused, ask me once
to approve it rather than designing from this brief alone, and ask me for the
files only if that fails too.

Files to read:

- `README.md`, above all "Design rules": they are the product's rules and they apply here
- `src/routes/+page.svelte` and `src/app.css`: the reader as it looks today, on a computer
- `src/lib/components/Line.svelte` and `src/lib/components/DefinitionPanel.svelte`: a line whose
  words can be tapped, and what a word shows
- `src/lib/components/ExplainPanel.svelte`: explaining a line, and "show English" as a deliberate
  second press
- `src/lib/components/NamePanel.svelte`: the characters' names and their readings

Five pictures of the real thing come with this brief:

- `unfolded-no-buttons.jpg`: the game on my phone, nothing over it
- `unfolded-gamehub-buttons.jpg`: the same, with the on-screen gamepad showing
- `unfolded-speaker-and-test-overlay.jpg`: a line with a speaker's name, and my throwaway test app
  on top. **Its look is not a starting point.** Its panel covers the character's face, which is
  what this design has to avoid.
- `unfolded-ds-emulator-dialogue.jpg` and `unfolded-ds-emulator-menu.jpg`: a Nintendo DS game in an
  emulator, a different layout altogether (below), with the same test app on top

Card: `c122` ("Read VNs on the phone: a screen-reading (OCR) source for yomu on Android, no
root").

## The problem

I read Japanese visual novels to learn the language. On a computer, yomu gets the game's text and
lets me look words up. On my phone there is nothing like it: the text is a picture inside the game,
so I can't tap a word, and switching to a dictionary app for each one kills the reading.

A test app proved the hard part. An Android app can read the game's text off the screen, without
root, about half a second after a line finishes, and draw exactly on top of the words. This brief
is for the real app.

## Who and where

One person, one hand or two, on a couch or a bus, for an hour at a time. The game matters more than
the tool: the art, the faces and the mood are why I'm there. **The measure of this design is how
little of the game it covers**, and how fast I get back to reading.

The phone is a foldable (Galaxy Z Fold). Sizes in dp:

|                     | Screen    | The game (16:9)       | What's left                                              |
| ------------------- | --------- | --------------------- | -------------------------------------------------------- |
| Unfolded, landscape | 823 x 707 | 823 x 463, at the top | 244 high, under the game                                 |
| Folded, landscape   | 905 x 369 | about 656 x 369       | about 125 on each side, or none if the game is stretched |

The unfolded row is measured. The folded one is worked out from the screen's size, not seen yet:
don't put anything essential in those side bars.

**The space under the game isn't always free.** With a PC game, an on-screen gamepad can fill it
(see the picture). So the design may use that space, but has to work without it.

**The game isn't always 16:9 with its text at the bottom.** Emulated games are the other half of what
I play. A DS game unfolded is two screens, one above the other, about 471 dp wide in the middle, with
the emulator's own buttons in the bars on both sides, and some half see-through over the game. Its
dialogue is at the bottom of the **upper** screen, so near the middle of the phone, with art above and
below it. The lower screen is a touch screen: a tap there is a move in the game. Its characters are
bigger, about 23 dp, and drawn in coarse pixels. So nothing can assume where the text is, or which
side of it is free: the card and the control find their place from the boxes I marked.

## Two modes

Each game remembers which mode it is in. Switching is quick, from inside the game.

### Study

The game's own text becomes the reader. There is no copy of the line in a panel: the words on
screen can be tapped, and **a tap on a word opens a small card for it**. A tap anywhere else goes
to the game and advances the story, as if yomu weren't there.

The card has the word, its reading, romaji, the dictionary form when it differs, and the meaning.
From there I can:

- go to the word before or after it, since a fingertip hits the wrong one
- fix it, if yomu misread it
- explain the line: its grammar, how the character is speaking, and then, behind a second press,
  the English. That press is deliberate and is recorded, which is a rule of the product.

A meaning is short for some words and long for others. The first glance answers "what is this
word"; the rest is there for whoever asks.

### Translate

For when I just want to follow the story. **The English covers the game's own text**, in the same
place, and nothing else is on screen. Choosing this mode is choosing to see English, so there is no
second press.

- The cover takes its colour from what's behind it. Some games have a plain text box; the one in
  the pictures has art behind the words.
- English is often longer than the Japanese. It has to stay readable in the space of one or two
  short lines. Say what happens when it doesn't fit.
- It arrives a moment after the line does, a few words at a time. Draw that moment: the Japanese
  must not be hidden before there is something to put there.
- When the game moves on, the old English goes at once. English over the wrong line is worse than
  none.
- I can see the Japanese again whenever I want, and open that one line as in Study.
- A tap on the cover should advance the game. Android gives a tap either to us or to the game, not
  to both, so "hold the cover to see the Japanese" may not be possible. Propose a way that doesn't
  depend on it, and show the hold as an extra if you think it's worth trying.

## Fixing a word

Reading a picture goes wrong. In the test, about 10 lines in 14 were right. The rest had one or two
bad characters, usually a rarer kanji taken for one that looks like it (軋 read as 軌), and
sometimes a character missing (昨日 read as 日).

Fixing one has to be quick enough to do in the middle of a scene:

1. **Type what I heard.** Most lines are voiced, so I often know the sound and not the kanji. One
   field takes kana, romaji (shown as kana while I type) or kanji, and lists the words read that
   way, those that look most like the misread one first. Typing is on the phone's own keyboard;
   yomu doesn't have one.
2. **Pick a lookalike**, when there was no voice.
3. **Add a character that's missing**, or remove an extra one.

Also:

- When yomu doubts a word (it isn't in the dictionary, for example), it can mark it. It never
  changes one by itself.
- A fix made before in the same game is offered the next time, not applied.
- The keyboard covers most of the screen, more so when folded. Draw what I still see above it: I
  need the misread word and what the game shows in its place. Opening the keyboard may pause some
  games; the design shouldn't depend on either.
- In a Japanese keyboard, Enter also confirms a conversion. That Enter must not send the fix.

## Starting

- **The first time.** Android makes me switch on an accessibility service by hand, and says in
  strong words that it can see my screen. Say plainly what yomu does with that: it reads only the
  boxes I mark, only in the games I choose, and only the text is sent, to my own yomu. It also has
  to say what to do when Android refuses the switch ("Allow restricted settings", in the app's
  page in Settings).
- **A new game.** I drag a box around the dialogue, tight, and optionally another around the
  speaker's name, then see what yomu read there and accept it or adjust. It's asked once per game
  and once more for the other screen shape, folded or unfolded.
- **The app's own screen**, outside a game: my games, with mode and boxes for each; whether the
  service is on; whether my yomu can be reached. Small. This isn't where reading happens.
- **Names.** Games draw them in decorated lettering that reads badly. I give each character a name
  and a reading once, and yomu matches the picture to that list.

## The control that's always there

Something has to be on screen for me to switch mode, pause, mark the box again or leave. Make it as
small and quiet as you can, movable, and never over the text. Propose what it is and where it
rests, folded and unfolded, and show it both asleep and open. If you can do without it, show how.

## Things it must get right

- **Small words.** The game's characters are about 15 dp wide unfolded and about 12 folded, and its
  lines are about 24 dp apart. A one-kanji word is far smaller than a fingertip. Say how the right
  word gets picked, and how a wrong one is put right in one press.
- **Any picture behind it.** Bright, dark, busy, red. Every mark, card and cover stays readable on
  all of them.
- **What marks the words.** The test app underlines every word, always. Decide whether words need a
  mark at all, and when.
- **Where the card goes.** It never covers the line it's about. Show it for a word at the start and
  at the end of a line, and on the last line of the game, unfolded and folded.
- **What stopped, and why.** yomu can't be reached; nothing could be read; the game doesn't allow
  its screen to be read; Android switched the service off; I left the game. Each says what happened
  and what to do, once, without covering the story. In Study, text I can read is worth more than a
  message about it.
- **Accessibility.** Contrast meets WCAG 2.2 AA over any scene, every control has a label and a
  target of at least 48 dp (words in the game's text can't, so the card's previous and next make up
  for it), text follows the phone's size setting up to 200%, colour is never the only sign, and
  motion respects "remove animations".
- **Plain words.** Name what a thing does for me. Not "OCR", "service" or "ingest" where I'd see
  it, except where Android itself uses the word.

yomu is dark only, and so is this. It should feel like the same product as the reader, but its
quiet greys were chosen for a black page, not for the top of a painting. Change what needs changing
and say what you changed.

Out of scope: a new desktop reader, reviewing flashcards, sharing translations or fixing them,
other people's accounts, and reading the game's files. The words I look up still go to yomu, as on
the computer.

## Sample lines

Use these, not the text in the pictures. The speaker is 小春 (こはる, Koharu).

|           | Japanese                                                                           | English                                                             |
| --------- | ---------------------------------------------------------------------------------- | ------------------------------------------------------------------- |
| Dialogue  | 「ねえ、昨日の約束、ちゃんと覚えてる？」                                           | "Hey, you do remember yesterday's promise, right?"                  |
| Narration | 彼女は少し笑って、古い鍵を机の上に置いた。                                         | She smiled a little and set the old key down on the desk.           |
| Two lines | 古い扉が軋んだ音を立てて、ゆっくりと開いた。／その先には、誰もいない教室があった。 | The old door creaked slowly open. Beyond it was an empty classroom. |

For a card: 約束, やくそく, yakusoku, "promise; appointment". For a fix: 軋んだ was read as 軌んだ, I
heard "kishinda", and it comes from 軋む, "to creak". For a missing character: 昨日 was read as 日.

Draw your own scenes behind them, one bright and one dark. Don't copy the game's art.

## What we need back

Unfolded is 823 x 707, folded is 905 x 369, both landscape. Draw the game in its place, so what is
covered can be judged.

1. Study, unfolded: resting, with nothing open. Then the card for 約束. Do both on the bright scene
   and the dark one.
2. Study, folded: the same two, and the card for a word on the last line.
3. Study, unfolded, with the on-screen gamepad filling the space underneath, and the card open.
4. The line explained, with the English still hidden, and then shown. Unfolded and folded.
5. Fixing 軌んだ by its sound, with the keyboard open. Unfolded and folded.
6. Fixing by lookalike, adding the missing 昨, a doubted word, and a fix offered from before.
7. Translate: waiting, arriving, finished, and the next line. On a plain text box and over art.
8. Translate with the two-line narration, where the English is too long; and seeing the Japanese
   again. Folded.
9. The control: asleep, open, and being moved. Unfolded and folded.
10. A new game: marking the dialogue, marking the name, and checking what was read. Unfolded, and
    the shorter version asked for when the phone is folded.
11. The first time: turning it on, and when Android refuses.
12. The app's own screen: my games, one game's settings, and its characters' names. Folded in
    portrait (369 x 905) and unfolded.
13. Each of the five ways it stops.
14. Board 1 with text at 200%.
15. The DS layout, unfolded: Study with a card open, Translate finished, and the control at rest.
16. A page of notes: how a tap finds its word, how long anything stays, what moves and how, the
    order a screen reader follows, and what you changed from the reader's look and why.

Before you finish, render every page and board you drew, at each width and
theme the brief asks for, and look at the result. Fix anything cut off,
overlapping, empty or unreadable, then render it again. Don't call a board done
from its markup alone.

At the end, give me the whole canvas as one .zip download: `project/canvas.json`
and every page and board in it, not only the page that is open. The page's HTML
download holds only the open page, so it is not the handoff.

When every board above is drawn, and not before, append ` [finished]` to the artifact's title and
close the page with the line `Status: finished`.
