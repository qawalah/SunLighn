package dev.qawalah.sunwhere.server;

public final class Main {
    public static void main(String[] args) throws Exception {
        Config c = Config.fromEnv();
        if (c.adminToken.isEmpty()) System.err.println("ADMIN_TOKEN is not set: the admin keys are off.");
        else if (c.adminToken.length() < 24) System.err.println("ADMIN_TOKEN is short: set one of 24 characters or more.");
        App app = new App(c);
        app.start();
        System.out.println("SunWhere server on port " + app.port() + ", data in " + c.dataDir.toAbsolutePath());
        Runtime.getRuntime().addShutdownHook(new Thread(app::stop));
    }
}
