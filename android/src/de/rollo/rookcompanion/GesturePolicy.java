package de.rollo.rookcompanion;
final class GesturePolicy {
 static boolean hold(boolean touching,boolean dragging,boolean fired){return touching&&!dragging&&!fired;}
 static boolean tap(boolean touching,boolean dragging,boolean fired){return touching&&!dragging&&!fired;}
 static boolean move(boolean touching,boolean fired){return touching&&!fired;}
}
