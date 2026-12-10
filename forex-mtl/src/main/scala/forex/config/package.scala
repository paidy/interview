package forex

import org.http4s.Uri
import pureconfig.ConfigReader
import pureconfig.error.CannotConvert

package object config {

  implicit val uriReader: ConfigReader[Uri] =
    ConfigReader[String].emap { string =>
      Uri
        .fromString(string)
        .left
        .map(failure => CannotConvert(string, "Uri", failure.sanitized))
        .filterOrElse(isHttpWithHost, CannotConvert(string, "Uri", "must be http or https with a host"))
    }

  private def isHttpWithHost(uri: Uri): Boolean =
    uri.scheme.exists(scheme => scheme == Uri.Scheme.http || scheme == Uri.Scheme.https) &&
      uri.host.exists(_.value.nonEmpty)

}
