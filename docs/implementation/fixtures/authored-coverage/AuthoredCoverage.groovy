package coverage

import com.blackbuild.klum.ast.Builder
import com.blackbuild.klum.ast.DSL
import groovy.transform.CompileStatic

@DSL
class Endpoint {
    int selection
    int moved
    String route

    @CompileStatic
    String getLabel() {
        if (selection > 0) { // coverage: getter branch
            return 'primary' // coverage: getter positive
        }
        return 'backup' // coverage: getter negative
    }

    @CompileStatic
    @Builder.Method
    void choose(int choice) {
        Closure<Integer> move = { int input ->
            return input * 2 // coverage: closure
        }
        if (choice > 0) { // coverage: moved branch
            setMoved(move.call(choice)) // coverage: moved positive
        } else {
            setMoved(-move.call(choice)) // coverage: moved negative
        }
    }

    @CompileStatic
    @Builder.Method
    @Builder.Assignment
    void routing(Map<String, String> values) {
        if (values.containsKey('primary')) { // coverage: assignment branch
            setRoute(values.get('primary')) // coverage: assignment positive
        } else {
            setRoute(values.get('backup')) // coverage: assignment negative
        }
    }
}

@CompileStatic
class CoverageMain {
    static void main(String[] args) {
        boolean positive = args[0] == 'positive'
        Endpoint endpoint = Endpoint.Create.With {
            // Call an ordinary generated setter and the policy wrapper around the authored Map operation.
            selection(positive ? 2 : -3)
            choose(positive ? 2 : -3)
            routing(positive ? [primary: 'one'] : [backup: 'two'])
        }
        assert endpoint.selection == (positive ? 2 : -3)
        assert endpoint.label == (positive ? 'primary' : 'backup')
        assert endpoint.moved == (positive ? 4 : 6)
        assert endpoint.route == (positive ? 'one' : 'two')
    }
}
