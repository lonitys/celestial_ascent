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

Scripts in titans/ and bosses/ reach the package through their lib (titanlib / bosslib put tools/art on the path).
Tests: ``cd tools/art && python -m unittest animkit.test_attacks``.
"""
