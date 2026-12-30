# yomu on the phone, on top of the game: round 2

Repository: https://github.com/masshirodev/yomu (public). Attach it with read-only access.

This continues the canvas you drew for `doc/briefs/PHONE-OVERLAY.md`:
https://claude.ai/artifact/23AHwMtvQnmDp4kGEZdh6A. **Add to that canvas, on new pages, and keep the
boards that are there.** If you can't open it, the whole of it is `doc/handoffs/PHONE-OVERLAY.zip` in
the repository.

I like it. The thin tab, no marks until I tap, the strip above the text, one word at a time in the
explanation, the fixing panel: all of that stays. Four things are missing.

Two pictures come with this brief, both of a Nintendo DS game on my phone, folded, with my throwaway
test app on top (its look is still not a starting point):

- `folded-landscape-ds-emulator.jpg`
- `folded-portrait-ds-emulator.jpg`

Card: `c122` ("Read VNs on the phone: a screen-reading (OCR) source for yomu on Android, no root").

## 1. The panels are mine to move, resize and hide

Boards 1b, 4a and 6a put the panel in the empty space under the game. The game I showed you happens
to leave that space. Many don't: they fill the screen, or their buttons fill the space. Your strip
over the game is a good answer to that, but yomu's guess about where to put things will sometimes be
wrong, and then I need to put it right myself.

- **Move:** I can drag the word card, the explanation and the fixing panel where I want them. The
  keyboard still decides where the fixing panel goes while I type.
- **Resize:** I can make the explanation smaller or larger. Small, it shows one point at a time, as
  in 4c; large, all of them, as in 4a. Say what the smallest and largest sizes are and what each
  shows. The word card is small already: decide whether it needs this too.
- **Hide:** one press puts everything away and leaves the game clear, and one press brings back what
  was open. While it's hidden, reading goes on.
- yomu remembers the place and size for each game and each screen shape, folded or unfolded, upright
  or on its side. There is a way back to the automatic place.
- A panel I moved can cover the game's text only if I put it there, and the drag shows me that, as
  9c does for the tab.
- Moving and resizing must also work without dragging, for a screen reader or an unsteady hand.
- None of this may add much to the card. It is good because it is small.

## 2. A magnifier for small words

Some games' text is too small to hit. The tap areas in 16a help, and so do ‹ and ›. I'd also like
this: **I hold my finger on the text and a magnifier opens above it, showing the line enlarged.** I
slide to the word I want, it's marked in the magnifier, and letting go opens its card.

- My finger never covers the magnifier, at either end of a line, on the first line and on the last.
- Sliding goes from word to word, and from one line to the next.
- Letting go away from the text closes it and does nothing.
- What it shows is the game's own picture, enlarged, so I can also use it just to look at a kanji.
- A quick tap still opens the card at once. Propose how long a hold is.
- In Translate the text is covered. Decide whether holding does anything there. Your 8f gives the
  hold another meaning, and yomu can't have both: one hold, one meaning, in both modes.
- Holding needs a way in for somebody who can't hold. ‹ and › may be enough; say so if they are.

## 3. Marking the box

Board 10a has a dot on each corner. I tried it on the phone, and placing it exactly is the hard part.

- The sides can be dragged too, and dragging the middle moves the whole box.
- My finger never hides the edge I'm placing: it can grab from outside the edge.
- An enlarged view of the corner or edge being dragged, if the magnifier above can do it.
- On the DS the panel in 10a has nowhere to go. Draw it there.

## 4. The DS, folded

Round 1 has the DS only unfolded. These are measured, in dp:

|                     | Screen    | Upper screen                | Lower screen                    | Dialogue                       |
| ------------------- | --------- | --------------------------- | ------------------------------- | ------------------------------ |
| Folded, upright     | 369 x 905 | full width, from 36 to 312  | full width, from 312 to 589     | from 238 to 309, across        |
| Folded, on its side | 905 x 369 | left, 491 wide, full height | right of it, 378 wide, 283 high | bottom left, 491 wide, 98 high |

**Upright**, the emulator's buttons are under the game: a row from 589 to 639, then nothing until
770, then the pad and the letters. That empty band is 130 dp high and is not beside the text.

**On its side**, the emulator's own pad sits half see-through over the left third of the dialogue,
and SELECT and START over its right end. I can move those away in the emulator, and yomu reads badly
until I do. So yomu should notice that it keeps misreading in the same place, and suggest moving the
game's buttons off the text, once.

## What we need back

New boards, on new pages of the same canvas. Draw the game in its place.

1. The word card and the explanation over a game that fills the whole unfolded screen, 823 x 707.
2. The explanation small, large, and being resized. Unfolded and folded.
3. A panel being moved, moved over the text, and put back to its automatic place.
4. Everything hidden, and what brings it back. Unfolded and folded.
5. The magnifier: on a word at the start of a line, at the end, and on the last line; sliding from
   one word to the next; and letting go. Unfolded and folded, on a bright scene and a dark one, and
   on the DS's pixel letters.
6. Holding in Translate, as you decided it.
7. Marking the box: dragging a side, dragging a corner, moving the whole box. Unfolded, folded, and
   on the DS.
8. The DS folded upright: resting, a word's card, the explanation, and Translate finished.
9. The DS folded on its side: the same four, and the suggestion to move the game's buttons.
10. Boards 2 and 5 with text at 200%.
11. A page of notes: what each gesture does and what else does the same thing, how a panel's place
    and size are remembered and undone, and anything in round 1 this changes.

Before you finish, render every page and board you drew, at each width and
theme the brief asks for, and look at the result. Fix anything cut off,
overlapping, empty or unreadable, then render it again. Don't call a board done
from its markup alone.

At the end, give me the whole canvas as one .zip download: `project/canvas.json`
and every page and board in it, not only the page that is open. The page's HTML
download holds only the open page, so it is not the handoff.

The title already ends in ` [finished]` from round 1. Take that off when you start. When every board
above is drawn, and not before, append ` [finished]` to the artifact's title again and close the new
notes page with the line `Status: finished`.
