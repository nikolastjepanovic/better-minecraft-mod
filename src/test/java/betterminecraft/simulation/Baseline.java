package betterminecraft.simulation;

import betterminecraft.jobs.Career;

/** Every activity alone, with the two careers that fit it best. Run it to see what an hour is worth. */
public final class Baseline {
    private Baseline() {
    }

    public static void main(String[] args) {
        Simulator.header();
        for (Activity activity : Activity.values()) {
            Simulator.print(Simulator.run("Only " + activity, 16, () -> world -> {
                world.careers(activity == Activity.EXPLORE ? Career.EXPLORER : activity == Activity.BUILD ? Career.BUILDER
                    : activity == Activity.FISH ? Career.FISHER : activity == Activity.MINE_DEEP || activity == Activity.CAVES ? Career.MINER : Career.FARMER, Career.HUNTER);
                world.play(activity, SimWorld.DAY);
                world.sellAll();
            }));
        }
        Simulator.print(Simulator.run("Only missions", 16, () -> world -> {
            long day = world.day();
            world.careers(Career.HUNTER, Career.EXPLORER);
            world.missions(3);
            world.sellAll();
            if (world.day() == day) {
                world.rest(SimWorld.DAY - world.now % 24000 / 1200.0);
            }
        }));
        Simulator.print(Simulator.run("Nothing at all", 16, () -> world -> world.rest(SimWorld.DAY)));
    }
}
