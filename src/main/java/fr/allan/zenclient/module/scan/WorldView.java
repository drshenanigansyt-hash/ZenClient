package fr.allan.zenclient.module.scan;

public interface WorldView {
    boolean passable(int i, int j, int k);

    boolean solid(int i, int j, int k);

    boolean resistant(int i, int j, int k);

    boolean bedrock(int i, int j, int k);
}
