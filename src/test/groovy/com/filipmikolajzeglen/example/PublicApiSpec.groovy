package com.filipmikolajzeglen.example

import java.nio.file.Path
import javax.tools.ToolProvider
import spock.lang.Specification
import spock.lang.TempDir

class PublicApiSpec extends Specification {
   @TempDir File output

   def "DTOs compile without example backend, JPA, security or assemblers"() {
      given:
      def cp = System.getProperty('java.class.path').split(java.util.regex.Pattern.quote(File.pathSeparator))
            .findAll { new File(it).name ==~ /(fmz-cqrs-core|fmz-values|lombok|jakarta.validation-api|jackson-.*)-.*[.]jar/ }
            .join(File.pathSeparator)
      def source = Path.of('src/main/java/com/filipmikolajzeglen/example')
      def files = ['ExampleEntityCreateCommandDTO', 'ExampleEntityUpdateCommandDTO', 'ExampleEntityQueryDTO',
                   'ExampleEntityDTO', 'ExampleEntityColumn', 'ExampleEntityId', 'ExampleMinutes']
            .collect { source.resolve(it + '.java').toString() }
      def args = ['-classpath', cp, '-sourcepath', output.absolutePath, '-d', output.absolutePath,
                  '--release', '21', '-proc:full'] + files

      expect:
      ToolProvider.systemJavaCompiler.run(null, null, null, args as String[]) == 0
   }
}
