package com.liftlogic.app.core.engine;

import com.liftlogic.app.core.model.Exercise;
import com.liftlogic.app.core.model.ExerciseCatalog;
import com.liftlogic.app.core.model.Gym;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * A graph of exercises. Two exercises are connected when one can replace the other,
 * and the edge weight says how different they are.
 *
 * When an exercise is not possible in a gym, the app looks for the closest
 * exercise that is possible. "Closest" is the shortest path in the graph,
 * found with Dijkstra's algorithm.
 */
public class SubstitutionGraph {

    /** A neighbour of a node and the distance to it. */
    private static final class Edge {
        final String to;
        final int distance;

        Edge(String to, int distance) {
            this.to = to;
            this.distance = distance;
        }
    }

    /** An entry of the priority queue in Dijkstra's algorithm. */
    private static final class Visit {
        final String id;
        final int distance;

        Visit(String id, int distance) {
            this.id = id;
            this.distance = distance;
        }
    }

    /** Adjacency list: exercise id to its neighbours. */
    private final Map<String, List<Edge>> edges = new HashMap<>();

    public SubstitutionGraph() {
        for (ExerciseCatalog.Link link : ExerciseCatalog.links()) {
            addEdge(link.from, link.to, link.distance);
            addEdge(link.to, link.from, link.distance);
        }
    }

    private void addEdge(String from, String to, int distance) {
        List<Edge> list = edges.get(from);
        if (list == null) {
            list = new ArrayList<>();
            edges.put(from, list);
        }
        list.add(new Edge(to, distance));
    }

    /**
     * Dijkstra's algorithm.
     *
     * @return the shortest distance from the start to every exercise that can be reached
     */
    public Map<String, Integer> shortestDistances(String startId) {
        Map<String, Integer> distances = new HashMap<>();
        PriorityQueue<Visit> queue = new PriorityQueue<>(16, new Comparator<Visit>() {
            @Override
            public int compare(Visit first, Visit second) {
                return Integer.compare(first.distance, second.distance);
            }
        });
        distances.put(startId, 0);
        queue.add(new Visit(startId, 0));

        while (!queue.isEmpty()) {
            Visit current = queue.poll();
            if (current.distance > distances.get(current.id)) {
                continue; // an old entry, a shorter way was already found
            }
            List<Edge> neighbours = edges.get(current.id);
            if (neighbours == null) {
                continue;
            }
            for (Edge edge : neighbours) {
                int distance = current.distance + edge.distance;
                Integer known = distances.get(edge.to);
                if (known == null || distance < known) {
                    distances.put(edge.to, distance);
                    queue.add(new Visit(edge.to, distance));
                }
            }
        }
        return distances;
    }

    /**
     * Exercises that can replace the wanted one in this gym, the most similar first.
     * A replacement must train the same main muscle, must be possible with the
     * equipment of the gym, and must not be in the blocked list.
     *
     * @param blockedIds ids that must not be suggested, may be empty
     * @param limit      the largest number of results
     */
    public List<Exercise> alternatives(Exercise wanted, Gym gym, Collection<String> blockedIds, int limit) {
        final Map<String, Integer> distances = shortestDistances(wanted.getId());
        List<Exercise> result = new ArrayList<>();
        for (Exercise candidate : ExerciseCatalog.forMuscle(wanted.getPrimary())) {
            boolean same = candidate.getId().equals(wanted.getId());
            boolean blocked = blockedIds.contains(candidate.getId());
            if (!same && !blocked && gym.has(candidate.getEquipment())) {
                result.add(candidate);
            }
        }
        // Exercises that the graph does not reach go to the end of the list.
        Collections.sort(result, new Comparator<Exercise>() {
            @Override
            public int compare(Exercise first, Exercise second) {
                return Integer.compare(distanceOf(distances, first), distanceOf(distances, second));
            }
        });
        return result.size() > limit ? new ArrayList<>(result.subList(0, limit)) : result;
    }

    /** The single best replacement, or null when the gym has nothing for this muscle. */
    public Exercise findSubstitute(Exercise wanted, Gym gym, Collection<String> blockedIds) {
        List<Exercise> best = alternatives(wanted, gym, blockedIds, 1);
        return best.isEmpty() ? null : best.get(0);
    }

    private static int distanceOf(Map<String, Integer> distances, Exercise exercise) {
        Integer distance = distances.get(exercise.getId());
        return distance == null ? Integer.MAX_VALUE : distance;
    }
}
