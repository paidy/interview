package forex

import org.http4s.Uri
import pureconfig.ConfigReader
import pureconfig.error.CannotConvert

package object config {

  implicit val uriReader: ConfigReader[Uri] =
    ConfigReader[String].emap { string =>
      Uri.fromString(string).left.map(failure => CannotConvert(string, "Uri", failure.sanitized))
    }

}
