# PlanRuler 1.12.1 · Moving dense plans

This patch keeps the [pipe controls and elbow library from 1.12.0](RELEASE_1.12.0.md).

When at least 200 measurements are visible on a page, a pan or pinch moves the last
complete set of value labels, leaders and tap targets with the document. A large
viewport change refreshes the layout during the gesture. Releasing the gesture
recalculates placement for the current view, including newly exposed labels.
Smaller plans continue to lay out the values on each frame.

The stress journey opens a 2,000-measurement plan, pans it twelve times,
pinches, reopens it and checks every measurement and the 1,000 m total. Each
250 ms pan must complete within three seconds including UI settling.
