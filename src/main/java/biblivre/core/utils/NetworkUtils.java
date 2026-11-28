/*******************************************************************************
 * Este arquivo é parte do Biblivre5.
 *
 * Biblivre5 é um software livre; você pode redistribuí-lo e/ou
 * modificá-lo dentro dos termos da Licença Pública Geral GNU como
 * publicada pela Fundação do Software Livre (FSF); na versão 3 da
 * Licença, ou (caso queira) qualquer versão posterior.
 *
 * Este programa é distribuído na esperança de que possa ser  útil,
 * mas SEM NENHUMA GARANTIA; nem mesmo a garantia implícita de
 * MERCANTIBILIDADE OU ADEQUAÇÃO PARA UM FIM PARTICULAR. Veja a
 * Licença Pública Geral GNU para maiores detalhes.
 *
 * Você deve ter recebido uma cópia da Licença Pública Geral GNU junto
 * com este programa, Se não, veja em <http://www.gnu.org/licenses/>.
 *
 * @author Alberto Wagner <alberto@biblivre.org.br>
 * @author Danniel Willian <danniel@biblivre.org.br>
 ******************************************************************************/
package biblivre.core.utils;

import jakarta.servlet.http.HttpServletRequest;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.SocketException;

/**
 * Client address helpers.
 *
 * <p>Both methods rely on {@link HttpServletRequest#getRemoteAddr()}. Behind a reverse proxy that
 * value is the real client only because {@code biblivre.core.network.TrustedProxyConfiguration}
 * resolves {@code X-Forwarded-For} from trusted proxies; never read that header directly, since any
 * client can send it.
 */
public class NetworkUtils {
    /**
     * Whether the request comes from the machine Biblivre runs on: a loopback address or one of its
     * own network interfaces.
     */
    public static boolean isLocalRequest(HttpServletRequest request) {
        InetAddress address;

        try {
            // Only parses IP literals; never triggers a DNS lookup.
            address = InetAddress.ofLiteral(request.getRemoteAddr());
        } catch (IllegalArgumentException | NullPointerException e) {
            return false;
        }

        if (address.isAnyLocalAddress() || address.isLoopbackAddress()) {
            return true;
        }

        try {
            return NetworkInterface.getByInetAddress(address) != null;
        } catch (SocketException e) {
            return false;
        }
    }

    public static String remoteIpAddress(final HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
