package betterminecraft;

/** Further parts of the play test, with the same helpers. */
abstract class MorePlay extends PlayTest {
    /** Plays this part if it is one of its own, or all of them. */
    abstract void play(String part) throws Exception;
}
