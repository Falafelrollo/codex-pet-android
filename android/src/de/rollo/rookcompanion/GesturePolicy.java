package de.rollo.rookcompanion;
final class GesturePolicy {
 static boolean hold(boolean touching,boolean dragging,boolean fired){return touching&&!dragging&&!fired;}
 static boolean tap(boolean touching,boolean dragging,boolean fired){return touching&&!dragging&&!fired;}
 static boolean doubleTap(long first,long second,long window){return first>=0&&second>=first&&second-first<=window;}
 static boolean move(boolean touching,boolean fired){return touching&&!fired;}
}
