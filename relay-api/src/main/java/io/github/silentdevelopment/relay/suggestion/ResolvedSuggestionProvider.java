package io.github.silentdevelopment.relay.suggestion;

import java.util.List;

public interface ResolvedSuggestionProvider<S> extends SuggestionProvider<S> {

    List<String> suggestResolved(ResolvedSuggestionContext<S> context);

    @Override
    default List<String> suggest(SuggestionContext<S> context) {
        return List.of();
    }

}
