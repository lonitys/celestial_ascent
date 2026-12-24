"""The boss animation toolkit, shared by tools/art/titans and tools/art/bosses (and every boss lane):

* ``animkit.clip``: Clip, Track, eases, envelopes, the bake (head rule, key reduction) and ``Retime`` (beats placed
  earlier by the clip's lead). titanlib and bosslib export these.
* ``animkit.rig``: forward kinematics, leg IK (``Legs``), arm IK (``reach``), on the family's geo_preview.
* ``animkit.check``: limb clipping and feet per clip; the model's anim script gives its bone groups (``CHECK``).
* ``animkit.sheet``: key-frame sheets and close views of a clip.
* ``animkit.timings``: the boss's timings from Java (tools/art/timings/<boss>.json).
* ``animkit.attacks``: attack clips made to Java's timings (``Attacks.clip``, ``Attacks.beat``: windows asserted, the
  lead, the stage pose), the export's check that a converted boss's attack clips carry their Retime, and the lead marker
  the export writes into each retimed attack animation (which ``animkit.contract`` checks on the file). Every converted
  boss's anim script uses it; none keeps a copy.
* ``animkit.contract``: what validate.py checks for a converted boss (lengths, stage poses).
* ``animkit.family``: a family's own modules (geo_preview, stage_preview, its lib), passed into the above.
* ``animkit.euler``: Euler keys that take the short way: solver output made continuous (``track``), settled on the
  triples a clip's neighbours start from (``settle``), sampled finer where a chain's per-axis lerp strays
  (``sample_finer``), solved keys whose triple is chosen with the fixed keys around them in view (``keys``), and the
  check on an exported file (``check``: no key pair turns the long way round, but on the bones a model lists as spinning
  on purpose). The Sun Herald uses it, and every titan: ``rig.Legs.apply(..., continuous=True)``, and the titans
  family's export runs the check on every model with its own ``SPINS``; ``seam_windows`` lists an exported file's
  seams, each with its window and what a frame inside it shows.
* ``animkit.played``: a model's animation file as GeckoLib plays it, for many poses at once (its sampling and its blends
  between clips, the bones' frames, a bone's lowest corner, the depth of one set of boxes in another), held to
  geo_preview and ``animkit.check`` by its tests: what a model's own checks of its written file run on (the First
  Ascendant's ``played_check``).

GeckoLib's blends between clips, which no clip's own checks see: from the frame last shown into the next clip's first
frame, each Euler angle, offset and scale lerped on its own, the same path at any blend length. A long prop can sweep
through the floor or the body on the way where neither clip does: out of a loop at any point of its cycle, out of a clip
a scene or the stagger cuts mid-swing, and between two Euler triples of one rotation (a twirl). bosses/
first_ascendant_anims.py checks every such seam of its file as GeckoLib plays it (``blend_check``, on ``animkit.played``)
and the Java side pops the ones no first frame clears (CelestialBoss.cutBlendTicks, FirstAscendant.CUT_POPS): 41 of the
knight's 63 cut seams, the worst of which would have taken his blade 14.4 below the floor and 6.2 into him. A command
can end his fight in any realm or skip a realm: the cuts into those scenes are checked and pop where they fail (Imperial
Lance into the death would take the blade 5.46 below the floor), but the loops' blends into them are not (idle_p3 into
the death takes it 5.8 into his body). Its module doc lists what is left.

Scripts in titans/ and bosses/ reach the package through their lib (titanlib / bosslib put tools/art on the path).
Tests: ``cd tools/art && python -m unittest animkit.test_attacks animkit.test_euler animkit.test_played animkit.test_rig``.
"""
