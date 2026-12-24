package com.upc.gessi.qrapids.app.config.libs;

import com.upc.gessi.qrapids.app.domain.repositories.AppUser.UserRepository;
import com.upc.gessi.qrapids.app.domain.models.Route;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.regex.Pattern;

public class RouteFilter {

    @Autowired
    UserRepository userRepository;

    private boolean DEBUG = false;

    private Logger logger = LoggerFactory.getLogger(RouteFilter.class);

    public boolean userURLAttemp( String url, List<Route> routes ) {

        boolean success = false;

        for ( Route route : routes ) {

            if( success ) break;

            else
                success = attempRoute( url, route.getPath() );
        }

        return success;
    }

    /**
     * Attemp URL user access
     * @param origin
     * @param path
     * @return
     */
    public boolean attempRoute(String origin, String path) {

        // Base url Request - tranformation to REGEX
        String pattern = urlToPattern( path );


        if (DEBUG)
            logger.info("Pattern: " + pattern);

        // Regext match
        return origin.matches( pattern );

    }

    /**
     * Filter URL user, URL conversion and globalization.
     * @param url
     * @return
     */
    public String urlToPattern( String url ){

        // We generalize url's client, after this pont the url accept everything.
        boolean globar_tool = ( url.contains("*") || url.contains("**") );

        // Requiremento to Pattern quote url, the function doesn't accept *
        // We remove the character
        url = url.replace("*","");
        char last_element = url.charAt( url.length() - 1 );

        // Catch last slash

        if ( last_element == ( (char) 47) && url.length() > 1)
            url = url.substring( 0, url.length() - 1 );


        // Create Regex to base url
        String pattern = Pattern.quote( url );

        if ( globar_tool )
            pattern = pattern + "|" + pattern + "(.{1,2083})" + "|" + pattern + "\\/";

        // Return successfully pattern
        return pattern;

    }

}
