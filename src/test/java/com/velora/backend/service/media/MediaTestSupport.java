package com.velora.backend.service.media;

import com.cloudinary.Cloudinary;

import java.util.Map;

/** Test helpers: a resolver for the fake cloud "demo" - nothing here talks to Cloudinary. */
public final class MediaTestSupport {

    public static final String CLOUD = "demo";

    private MediaTestSupport() {
    }

    public static CloudinaryAssetResolver resolver() {
        return new CloudinaryAssetResolver(new Cloudinary(Map.of("cloud_name", CLOUD, "api_key", "k", "api_secret", "s")));
    }

    /** A delivery URL the resolver recognises as this app's own asset. */
    public static String url(String publicId) {
        return "https://res.cloudinary.com/" + CLOUD + "/image/upload/v1/" + publicId + ".jpg";
    }
}
