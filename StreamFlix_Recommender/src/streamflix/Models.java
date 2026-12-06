package streamflix;

import java.util.ArrayList;
import java.util.List;

final class Models {
    private Models() {}

    static class User {
        String id, fullName, username, passwordHash, role;
        User(String id, String fullName, String username, String passwordHash, String role) {
            this.id=id; this.fullName=fullName; this.username=username; this.passwordHash=passwordHash; this.role=role;
        }
    }

    static class Movie {
        String id, title, genres, description;
        int year, duration;
        Movie(String id, String title, String genres, int year, int duration, String description) {
            this.id=id; this.title=title; this.genres=genres; this.year=year; this.duration=duration; this.description=description;
        }
        List<String> genreList() {
            List<String> out = new ArrayList<String>();
            if (genres != null) {
                for (String g : genres.split(",")) {
                    String value=g.trim();
                    if (!value.isEmpty()) out.add(value);
                }
            }
            return out;
        }
    }

    static class Rating {
        String userId, movieId;
        int value;
        long createdAt;
        Rating(String userId, String movieId, int value, long createdAt) {
            this.userId=userId; this.movieId=movieId; this.value=value; this.createdAt=createdAt;
        }
    }

    static class Watch {
        String userId, movieId;
        long watchedAt;
        Watch(String userId, String movieId, long watchedAt) {
            this.userId=userId; this.movieId=movieId; this.watchedAt=watchedAt;
        }
    }
}
